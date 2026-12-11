package com.waimai.controller;

import com.waimai.common.context.UserContext;
import com.waimai.common.exception.BizException;
import com.waimai.common.result.R;
import com.waimai.common.result.ResultCode;
import com.waimai.common.util.RateLimitUtil;
import com.waimai.dto.WebDTO;
import com.waimai.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    /** 登录/注册限流：同一 IP 60 秒内最多 10 次（设计文档第 9 章） */
    private static final int AUTH_RATE_LIMIT = 10;
    private static final int AUTH_RATE_WINDOW_SECONDS = 60;

    /** 验证码刷新限流放宽到每分钟 60 次，避免频繁点击换一张误触发登录限流 */
    private static final int CAPTCHA_RATE_LIMIT = 60;

    private final AuthService authService;
    private final RateLimitUtil rateLimitUtil;

    @GetMapping("/captcha")
    public R<Map<String, Object>> captcha(@RequestParam(defaultValue = "false") boolean preview,
                                          HttpServletRequest request) {
        String ip = RateLimitUtil.clientIp(request);
        if (!rateLimitUtil.allow("rl:captcha:" + ip, CAPTCHA_RATE_LIMIT, AUTH_RATE_WINDOW_SECONDS)) {
            throw new BizException(ResultCode.TOO_MANY_REQUESTS, "刷新过于频繁，请稍后再试");
        }
        return R.ok(authService.generateCaptcha(preview));
    }

    @PostMapping("/register")
    public R<Map<String, Object>> register(@RequestBody WebDTO.RegisterReq req, HttpServletRequest request) {
        checkRate(request, "register");
        return R.ok(authService.register(req));
    }

    @PostMapping("/login")
    public R<Map<String, Object>> login(@RequestBody WebDTO.LoginReq req, HttpServletRequest request) {
        checkRate(request, "login");
        return R.ok(authService.login(
                req.getPhone(),
                req.getPassword(),
                Boolean.TRUE.equals(req.getRemember()),
                req.getCaptchaId(),
                req.getCaptchaCode()
        ));
    }

    @PostMapping("/refresh")
    public R<Map<String, Object>> refresh(@RequestBody WebDTO.RefreshReq req, HttpServletRequest request) {
        checkRate(request, "refresh");
        return R.ok(authService.refresh(req.getRefreshToken()));
    }

    @PostMapping("/logout")
    public R<Void> logout(@RequestBody(required = false) WebDTO.LogoutReq req, HttpServletRequest request) {
        String bearer = extractBearer(request);
        authService.logout(bearer, req == null ? null : req.getRefreshToken());
        return R.ok();
    }

    @PostMapping("/change-password")
    public R<Void> changePassword(@RequestBody WebDTO.ChangePasswordReq req, HttpServletRequest request) {
        authService.changePassword(
                UserContext.userId(),
                req.getOldPassword(),
                req.getNewPassword(),
                extractBearer(request)
        );
        return R.ok();
    }

    @GetMapping("/me")
    public R<Map<String, Object>> me() {
        return R.ok(authService.me(UserContext.userId()));
    }

    private String extractBearer(HttpServletRequest request) {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            return header.substring(7);
        }
        return null;
    }

    /** IP 维度限流：挡撞库与批量注册；Redis 不可用时由 RateLimitUtil 自动放行 */
    private void checkRate(HttpServletRequest request, String scene) {
        String ip = RateLimitUtil.clientIp(request);
        if (!rateLimitUtil.allow("rl:" + scene + ":" + ip, AUTH_RATE_LIMIT, AUTH_RATE_WINDOW_SECONDS)) {
            throw new BizException(ResultCode.TOO_MANY_REQUESTS, "操作过于频繁，请 1 分钟后再试");
        }
    }
}
