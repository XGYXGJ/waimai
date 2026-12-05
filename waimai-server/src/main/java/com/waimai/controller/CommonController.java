package com.waimai.controller;

import com.waimai.client.AmapClient;
import com.waimai.common.annotation.PublicApi;
import com.waimai.common.result.R;
import com.waimai.service.SysConfigService;
import com.waimai.storage.HybridStorageService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;

@RestController
@RequestMapping("/api/common")
@RequiredArgsConstructor
public class CommonController {

    private final SysConfigService sysConfigService;
    private final AmapClient amapClient;
    private final HybridStorageService storageService;

    @GetMapping("/health")
    public R<String> health() {
        return R.ok("ok");
    }

    /** 地图 Key（前端渲染用，用户端/骑手端/商户端调用）。JS API 2.0 需配套安全密钥。 */
    @GetMapping("/config/map")
    public R<Map<String, Object>> mapConfig() {
        String jsKey = sysConfigService.get("map.js_key");
        String securityCode = sysConfigService.get("map.security_code");
        Map<String, Object> m = new java.util.HashMap<>();
        m.put("jsKey", jsKey == null ? "" : jsKey);
        m.put("securityCode", securityCode == null ? "" : securityCode);
        return R.ok(m);
    }

    /** 地理编码（后端调高德 Web 服务，未配 Key 时静默返回空坐标） */
    @PublicApi
    @GetMapping("/map/geocode")
    public R<Map<String, Object>> geocode(@RequestParam String address) {
        if (address == null || address.isBlank()) {
            return R.fail(400, "地址不能为空");
        }
        double[] coords = amapClient.geocode(address.trim());
        Map<String, Object> resp = new java.util.LinkedHashMap<>();
        resp.put("resolved", coords != null);
        if (coords != null) {
            resp.put("lng", coords[0]);
            resp.put("lat", coords[1]);
        }
        return R.ok(resp);
    }

    /** 对外公开的对象存储回退配置（不含任何密钥，供前端裂图自动切本地兜底） */
    @PublicApi
    @GetMapping("/storage/public-config")
    public R<Map<String, Object>> storagePublicConfig() {
        return R.ok(storageService.publicConfig());
    }

    /** 图片上传：本地双写兜底 + 优先上传线上 OSS（失败自动降级返回本地 URL） */
    @PostMapping("/upload")
    public R<Map<String, Object>> upload(@RequestParam("file") MultipartFile file) {
        try {
            if (file == null || file.isEmpty()) {
                return R.fail(400, "文件为空");
            }
            return R.ok(storageService.upload(file));
        } catch (Exception e) {
            return R.fail(500, "上传失败: " + e.getMessage());
        }
    }
}
