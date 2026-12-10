package com.waimai.service;

import com.waimai.common.exception.BizException;
import com.waimai.common.result.ResultCode;
import com.waimai.common.util.JwtUtil;
import com.waimai.entity.User;
import com.waimai.mapper.MerchantMapper;
import com.waimai.mapper.RiderMapper;
import com.waimai.mapper.UserMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Duration;
import java.util.Date;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * 账号安全闭环单元测试：
 * 覆盖 SVG 算术验证码、连续失败锁定、改密吊销全端历史 Token、主动登出拉黑及刷新拒收。
 */
@ExtendWith(MockitoExtension.class)
class AuthSecurityServiceTest {

    @Mock private UserMapper userMapper;
    @Mock private MerchantMapper merchantMapper;
    @Mock private RiderMapper riderMapper;
    @Mock private TokenBlacklistService tokenBlacklistService;
    @Mock private StringRedisTemplate redis;
    @Mock private ValueOperations<String, String> valueOps;

    private JwtUtil jwtUtil;
    private AuthService authService;
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();

    @BeforeEach
    void setUp() {
        jwtUtil = new JwtUtil();
        ReflectionTestUtils.setField(jwtUtil, "secret", "unit-test-jwt-secret-key-0123456789abcdef0123456789");
        ReflectionTestUtils.setField(jwtUtil, "accessTtlHours", 2L);
        ReflectionTestUtils.setField(jwtUtil, "refreshTtlDays", 7L);

        lenient().when(redis.opsForValue()).thenReturn(valueOps);
        authService = new AuthService(userMapper, merchantMapper, riderMapper, jwtUtil, tokenBlacklistService, redis);
    }

    @Test
    @DisplayName("生成图形算术验证码返回 SVG DataURL 并写入 Redis")
    void generateCaptcha_success() {
        Map<String, Object> cap = authService.generateCaptcha();
        assertNotNull(cap.get("captchaId"));
        assertTrue(String.valueOf(cap.get("image")).startsWith("data:image/svg+xml;base64,"));
        verify(valueOps).set(startsWith("auth:captcha:"), anyString(), eq(Duration.ofMinutes(5)));
    }

    @Test
    @DisplayName("连续密码错误达到 5 次后账号锁定 10 分钟")
    void login_lockedAfterFiveFailures() {
        when(valueOps.get("auth:fail:13800000001")).thenReturn("5");
        BizException ex = assertThrows(BizException.class,
                () -> authService.login("13800000001", "wrong", false, null, null));
        assertEquals(ResultCode.TOO_MANY_REQUESTS, ex.getCode());
        assertTrue(ex.getMessage().contains("锁定"));
        verifyNoInteractions(userMapper);
    }

    @Test
    @DisplayName("连续错误 3 次后未传验证码被拦截要求输入验证码")
    void login_requiresCaptchaAfterThreeFailures() {
        when(valueOps.get("auth:fail:13800000001")).thenReturn("3");
        BizException ex = assertThrows(BizException.class,
                () -> authService.login("13800000001", "123456", false, null, null));
        assertTrue(ex.getMessage().contains("验证码"));
    }

    @Test
    @DisplayName("错误验证码一次性消费并拒绝登录")
    void login_wrongCaptchaRejected() {
        when(valueOps.get("auth:fail:13800000001")).thenReturn("3");
        when(valueOps.get("auth:captcha:cid-1")).thenReturn("9");
        BizException ex = assertThrows(BizException.class,
                () -> authService.login("13800000001", "123456", false, "cid-1", "10"));
        assertTrue(ex.getMessage().contains("验证码错误"));
        verify(redis).delete("auth:captcha:cid-1");
    }

    @Test
    @DisplayName("修改密码校验原密码、更新哈希并吊销历史全部 Token")
    void changePassword_successAndRevokesTokens() {
        User u = new User();
        u.setId(101L);
        u.setPhone("13800000001");
        u.setStatus(1);
        u.setPasswordHash(encoder.encode("oldPass123"));
        when(userMapper.selectById(101L)).thenReturn(u);

        String access = jwtUtil.genAccessToken(101L, "USER");
        authService.changePassword(101L, "oldPass123", "newPass456", access);

        ArgumentCaptor<User> cap = ArgumentCaptor.forClass(User.class);
        verify(userMapper).updateById(cap.capture());
        assertTrue(encoder.matches("newPass456", cap.getValue().getPasswordHash()));
        verify(tokenBlacklistService).revokeUserBeforeNow(101L);
        verify(tokenBlacklistService).blacklist(eq(access), any(Date.class));
        verify(redis).delete("auth:fail:13800000001");
    }

    @Test
    @DisplayName("主动登出将 Access 与 Refresh Token 同步写入黑名单")
    void logout_blacklistsBothTokens() {
        String access = jwtUtil.genAccessToken(101L, "USER");
        String refresh = jwtUtil.genRefreshToken(101L, "USER");
        authService.logout(access, refresh);
        verify(tokenBlacklistService).blacklist(eq(access), any(Date.class));
        verify(tokenBlacklistService).blacklist(eq(refresh), any(Date.class));
    }

    @Test
    @DisplayName("已拉黑的 Refresh Token 无法换发新凭证")
    void refresh_rejectsBlacklistedToken() {
        String refresh = jwtUtil.genRefreshToken(101L, "USER");
        when(tokenBlacklistService.isBlacklisted(refresh)).thenReturn(true);
        BizException ex = assertThrows(BizException.class, () -> authService.refresh(refresh));
        assertEquals(ResultCode.UNAUTHORIZED, ex.getCode());
    }
}
