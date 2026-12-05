package com.waimai.controller;

import com.waimai.common.annotation.PublicApi;
import com.waimai.common.context.UserContext;
import com.waimai.common.result.R;
import com.waimai.dto.WebDTO;
import com.waimai.service.ShopTrafficService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

/**
 * 店铺流量埋点采集接口（公开，已登录自动绑定 userId，未登录按访客标识去重）。
 */
@RestController
@RequestMapping("/api/traffic")
@RequiredArgsConstructor
public class TrafficController {

    private final ShopTrafficService shopTrafficService;

    @PublicApi
    @PostMapping("/track")
    public R<Void> track(@RequestBody WebDTO.TrafficTrackReq req, HttpServletRequest request) {
        String ip = request.getHeader("X-Forwarded-For");
        if (ip == null || ip.isBlank()) ip = request.getRemoteAddr();
        shopTrafficService.track(UserContext.userId(), ip, req);
        return R.ok();
    }
}
