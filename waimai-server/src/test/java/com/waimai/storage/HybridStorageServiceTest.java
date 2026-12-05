package com.waimai.storage;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.*;

class HybridStorageServiceTest {

    @TempDir
    Path tempDir;

    @Test
    void upload_prefersOnlineOssAndKeepsLocalBackup() throws Exception {
        StorageProperties props = new StorageProperties();
        props.setProvider("aliyun-oss");
        props.setPreferOnline(true);
        props.setLocalDir(tempDir.toString());

        ObjectStorageProvider mockOss = stubProvider("aliyun-oss", "https://demo.oss-cn-beijing.aliyuncs.com", "waimai/", new AtomicBoolean(false));
        HybridStorageService svc = new HybridStorageService(props, List.of(mockOss), tempDir.toString());

        byte[] data = "hello-image".getBytes(StandardCharsets.UTF_8);
        Map<String, Object> res = svc.uploadBytes("demo/test.jpg", data, "image/jpeg");

        assertEquals("https://demo.oss-cn-beijing.aliyuncs.com/waimai/demo/test.jpg", res.get("url"));
        assertEquals("/uploads/demo/test.jpg", res.get("localUrl"));
        assertEquals("aliyun-oss", res.get("provider"));
        assertEquals(false, res.get("fallback"));

        // 本地兜底副本必须同时落盘
        Path localCopy = tempDir.resolve("demo/test.jpg");
        assertTrue(Files.exists(localCopy));
        assertArrayEquals(data, Files.readAllBytes(localCopy));

        // 线上解析优先返回 OSS URL
        assertEquals(
                "https://demo.oss-cn-beijing.aliyuncs.com/waimai/demo/test.jpg",
                svc.resolveOnlineUrlIfAvailable("demo/test.jpg"));
    }

    @Test
    void upload_fallsBackToLocalAndEntersCooldownWhenOssFails() throws Exception {
        StorageProperties props = new StorageProperties();
        props.setProvider("aliyun-oss");
        props.setPreferOnline(true);
        props.setLocalDir(tempDir.toString());

        AtomicBoolean shouldFail = new AtomicBoolean(true);
        ObjectStorageProvider mockOss = stubProvider("aliyun-oss", "https://demo.oss-cn-beijing.aliyuncs.com", "waimai/", shouldFail);
        HybridStorageService svc = new HybridStorageService(props, List.of(mockOss), tempDir.toString());

        Map<String, Object> res = svc.uploadBytes("demo/fallback.png", "png-bytes".getBytes(StandardCharsets.UTF_8), "image/png");

        assertEquals("/uploads/demo/fallback.png", res.get("url"));
        assertEquals("local", res.get("provider"));
        assertEquals(true, res.get("fallback"));
        assertTrue(Files.exists(tempDir.resolve("demo/fallback.png")));

        // 熔断冷却期内不重复撞击故障 OSS，直接返回 null 走本地直出
        assertNull(svc.resolveOnlineUrlIfAvailable("demo/fallback.png"));
        assertTrue(((Number) svc.status().get("cooldownRemainSec")).longValue() > 0);
    }

    @Test
    void providerSwitch_routesToSwappedCustomOssImplementation() throws Exception {
        StorageProperties props = new StorageProperties();
        props.setProvider("custom-cos");
        props.setPreferOnline(true);
        props.setLocalDir(tempDir.toString());

        ObjectStorageProvider ali = stubProvider("aliyun-oss", "https://ali.example.com", "waimai/", new AtomicBoolean(false));
        ObjectStorageProvider cos = stubProvider("custom-cos", "https://cos.example.com", "assets/", new AtomicBoolean(false));
        HybridStorageService svc = new HybridStorageService(props, List.of(ali, cos), tempDir.toString());

        Map<String, Object> res = svc.uploadBytes("a.webp", "webp".getBytes(StandardCharsets.UTF_8), "image/webp");
        assertEquals("custom-cos", res.get("provider"));
        assertEquals("https://cos.example.com/assets/a.webp", res.get("url"));
    }

    @Test
    void resolveLocalFile_blocksPathTraversal() {
        StorageProperties props = new StorageProperties();
        props.setLocalDir(tempDir.toString());
        HybridStorageService svc = new HybridStorageService(props, List.of(), tempDir.toString());

        assertThrows(IllegalArgumentException.class, () -> svc.resolveLocalFile("../../etc/passwd"));
    }

    private static ObjectStorageProvider stubProvider(String name, String domain, String prefix, AtomicBoolean fail) {
        return new ObjectStorageProvider() {
            @Override public String providerName() { return name; }
            @Override public boolean isConfigured() { return true; }
            @Override public String upload(String key, byte[] content, String contentType) {
                if (fail.get()) throw new IllegalStateException("mock oss outage");
                return buildPublicUrl(key);
            }
            @Override public boolean exists(String key) {
                if (fail.get()) throw new IllegalStateException("mock oss outage");
                return true;
            }
            @Override public boolean delete(String key) { return !fail.get(); }
            @Override public String buildPublicUrl(String key) { return domain + "/" + prefix + key; }
            @Override public String publicDomain() { return domain; }
            @Override public String keyPrefix() { return prefix; }
        };
    }
}
