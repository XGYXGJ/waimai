package com.waimai.storage;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 统一对象存储配置（支持通过 provider 切换阿里云 OSS / 本地 / 后续自定义云存储实现）。
 */
@Data
@Component
@ConfigurationProperties(prefix = "waimai.storage")
public class StorageProperties {

    /** 当前激活的云端存储提供方名称，如 aliyun-oss / local / minio / tencent-cos */
    private String provider = "aliyun-oss";

    /** 是否优先使用线上 OSS（true = 优先返回/跳转 OSS，不可用时自动降级本地兜底） */
    private boolean preferOnline = true;

    /** 本地兜底素材目录（双写副本与离线回退根目录） */
    private String localDir = "./uploads";

    /** 本地访问前缀 */
    private String localUrlPrefix = "/uploads";

    private Oss oss = new Oss();

    @Data
    public static class Oss {
        private boolean enabled = true;
        private String endpoint = "";
        private String bucket = "";
        private String domain = "";
        private String prefix = "waimai/";
        private String accessKeyId = "";
        private String accessKeySecret = "";
        private int connectTimeoutMs = 3000;
        private int readTimeoutMs = 15000;

        /** 归一化前缀：空字符串或以 / 结尾且不以 / 开头 */
        public String normalizedPrefix() {
            if (prefix == null || prefix.isBlank()) return "";
            String p = prefix.trim().replace("\\", "/");
            while (p.startsWith("/")) p = p.substring(1);
            if (!p.isEmpty() && !p.endsWith("/")) p = p + "/";
            return p;
        }

        /** 对外公网访问基址（未显式配置 domain 时自动按 https://{bucket}.{endpoint} 拼接） */
        public String resolvedDomain() {
            if (domain != null && !domain.isBlank()) {
                String d = domain.trim();
                while (d.endsWith("/")) d = d.substring(0, d.length() - 1);
                return d;
            }
            if (bucket == null || bucket.isBlank() || endpoint == null || endpoint.isBlank()) {
                return "";
            }
            String ep = endpoint.trim().replaceFirst("^https?://", "");
            while (ep.endsWith("/")) ep = ep.substring(0, ep.length() - 1);
            return "https://" + bucket.trim() + "." + ep;
        }
    }
}
