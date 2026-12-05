package com.waimai.storage;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.Locale;

/**
 * 阿里云 OSS 对象存储提供方（纯 JDK HttpClient + 标准 OSS V1 HMAC-SHA1 REST 签名）。
 *
 * <p>零外部 SDK / JAXB 依赖冲突，天然兼容 JDK 17/21 与容器部署；
 * 仅依赖 {@code .env} 中配置的 endpoint / bucket / accessKeyId / accessKeySecret。
 */
@Slf4j
@Component
public class AliyunOssStorageProvider implements ObjectStorageProvider {

    private static final DateTimeFormatter RFC1123_GMT =
            DateTimeFormatter.ofPattern("EEE, dd MMM yyyy HH:mm:ss 'GMT'", Locale.US)
                    .withZone(ZoneOffset.UTC);

    private final StorageProperties props;
    private final HttpClient httpClient;

    public AliyunOssStorageProvider(StorageProperties props) {
        this.props = props;
        int connectMs = Math.max(1000, props.getOss().getConnectTimeoutMs());
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(connectMs))
                .build();
    }

    @Override
    public String providerName() {
        return "aliyun-oss";
    }

    @Override
    public boolean isConfigured() {
        StorageProperties.Oss oss = props.getOss();
        return oss != null
                && oss.isEnabled()
                && notBlank(oss.getEndpoint())
                && notBlank(oss.getBucket())
                && notBlank(oss.getAccessKeyId())
                && notBlank(oss.getAccessKeySecret());
    }

    @Override
    public String upload(String relativeKey, byte[] content, String contentType) throws Exception {
        ensureConfigured();
        String fullKey = fullObjectKey(relativeKey);
        String mime = (contentType == null || contentType.isBlank()) ? "application/octet-stream" : contentType;
        String date = RFC1123_GMT.format(ZonedDateTime.now(ZoneOffset.UTC));
        String auth = sign("PUT", mime, date, fullKey);

        URI uri = URI.create(buildApiUrl(fullKey));
        HttpRequest req = HttpRequest.newBuilder(uri)
                .timeout(Duration.ofMillis(Math.max(3000, props.getOss().getReadTimeoutMs())))
                .header("Date", date)
                .header("Content-Type", mime)
                .header("Authorization", auth)
                .PUT(HttpRequest.BodyPublishers.ofByteArray(content))
                .build();

        HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
            throw new IllegalStateException("Aliyun OSS PUT 失败 HTTP " + resp.statusCode() + ": " + trimBody(resp.body()));
        }
        return buildPublicUrl(relativeKey);
    }

    @Override
    public boolean exists(String relativeKey) throws Exception {
        ensureConfigured();
        String fullKey = fullObjectKey(relativeKey);
        String date = RFC1123_GMT.format(ZonedDateTime.now(ZoneOffset.UTC));
        String auth = sign("HEAD", "", date, fullKey);

        URI uri = URI.create(buildApiUrl(fullKey));
        HttpRequest req = HttpRequest.newBuilder(uri)
                .timeout(Duration.ofMillis(Math.max(2000, props.getOss().getConnectTimeoutMs())))
                .header("Date", date)
                .header("Authorization", auth)
                .method("HEAD", HttpRequest.BodyPublishers.noBody())
                .build();

        HttpResponse<Void> resp = httpClient.send(req, HttpResponse.BodyHandlers.discarding());
        if (resp.statusCode() == 200) return true;
        if (resp.statusCode() == 404) return false;
        throw new IllegalStateException("Aliyun OSS HEAD 失败 HTTP " + resp.statusCode());
    }

    @Override
    public boolean delete(String relativeKey) throws Exception {
        ensureConfigured();
        String fullKey = fullObjectKey(relativeKey);
        String date = RFC1123_GMT.format(ZonedDateTime.now(ZoneOffset.UTC));
        String auth = sign("DELETE", "", date, fullKey);

        URI uri = URI.create(buildApiUrl(fullKey));
        HttpRequest req = HttpRequest.newBuilder(uri)
                .timeout(Duration.ofMillis(Math.max(3000, props.getOss().getReadTimeoutMs())))
                .header("Date", date)
                .header("Authorization", auth)
                .DELETE()
                .build();

        HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        return resp.statusCode() >= 200 && resp.statusCode() < 300;
    }

    @Override
    public String buildPublicUrl(String relativeKey) {
        String domain = props.getOss().resolvedDomain();
        String fullKey = fullObjectKey(relativeKey);
        return domain + "/" + encodePathSegments(fullKey);
    }

    @Override
    public String publicDomain() {
        return props.getOss().resolvedDomain();
    }

    @Override
    public String keyPrefix() {
        return props.getOss().normalizedPrefix();
    }

    private String fullObjectKey(String relativeKey) {
        String clean = sanitizeRelativeKey(relativeKey);
        return props.getOss().normalizedPrefix() + clean;
    }

    private String buildApiUrl(String fullKey) {
        StorageProperties.Oss oss = props.getOss();
        String ep = oss.getEndpoint().trim().replaceFirst("^https?://", "");
        while (ep.endsWith("/")) ep = ep.substring(0, ep.length() - 1);
        return "https://" + oss.getBucket().trim() + "." + ep + "/" + encodePathSegments(fullKey);
    }

    private String sign(String method, String contentType, String date, String fullKey) throws Exception {
        StorageProperties.Oss oss = props.getOss();
        String canonicalResource = "/" + oss.getBucket().trim() + "/" + fullKey;
        String stringToSign = method + "\n\n" + contentType + "\n" + date + "\n" + canonicalResource;

        Mac mac = Mac.getInstance("HmacSHA1");
        mac.init(new SecretKeySpec(oss.getAccessKeySecret().trim().getBytes(StandardCharsets.UTF_8), "HmacSHA1"));
        String sig = Base64.getEncoder().encodeToString(mac.doFinal(stringToSign.getBytes(StandardCharsets.UTF_8)));
        return "OSS " + oss.getAccessKeyId().trim() + ":" + sig;
    }

    private void ensureConfigured() {
        if (!isConfigured()) {
            throw new IllegalStateException("阿里云 OSS 尚未启用或配置不完整");
        }
    }

    static String sanitizeRelativeKey(String relativeKey) {
        if (relativeKey == null) return "";
        String s = relativeKey.trim().replace("\\", "/");
        while (s.startsWith("/")) s = s.substring(1);
        return s;
    }

    private static String encodePathSegments(String key) {
        String[] parts = key.split("/");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < parts.length; i++) {
            if (i > 0) sb.append('/');
            sb.append(URLEncoder.encode(parts[i], StandardCharsets.UTF_8).replace("+", "%20"));
        }
        return sb.toString();
    }

    private static boolean notBlank(String s) {
        return s != null && !s.isBlank();
    }

    private static String trimBody(String s) {
        if (s == null) return "";
        String clean = s.replaceAll("\\s+", " ").trim();
        return clean.length() > 240 ? clean.substring(0, 240) : clean;
    }
}
