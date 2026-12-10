package com.waimai.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.waimai.common.exception.BizException;
import com.waimai.common.result.ResultCode;
import com.waimai.common.util.JwtUtil;
import com.waimai.dto.WebDTO;
import com.waimai.entity.Merchant;
import com.waimai.entity.Rider;
import com.waimai.entity.User;
import com.waimai.mapper.MerchantMapper;
import com.waimai.mapper.RiderMapper;
import com.waimai.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService {

    private static final Set<String> REGISTERABLE = Set.of("USER", "MERCHANT", "RIDER");

    /** 勾选「30 天免登录」后 refresh token 的有效天数（硬过期：刷新不延长总时长） */
    private static final long REMEMBER_REFRESH_DAYS = 30;
    /** 连续密码错误阈值：≥3 次要求图形验证码，≥5 次锁定 10 分钟 */
    private static final int CAPTCHA_REQUIRED_FAILS = 3;
    private static final int MAX_LOGIN_FAILS = 5;
    private static final Duration LOGIN_FAIL_TTL = Duration.ofMinutes(10);
    private static final Duration CAPTCHA_TTL = Duration.ofMinutes(5);
    private static final String PREFIX_LOGIN_FAIL = "auth:fail:";
    private static final String PREFIX_CAPTCHA = "auth:captcha:";

    private final UserMapper userMapper;
    private final MerchantMapper merchantMapper;
    private final RiderMapper riderMapper;
    private final JwtUtil jwtUtil;
    private final TokenBlacklistService tokenBlacklistService;
    private final StringRedisTemplate redis;
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();

    @Transactional
    public Map<String, Object> register(WebDTO.RegisterReq req) {
        if (req.getPhone() == null || req.getPhone().isBlank()
                || req.getPassword() == null || req.getPassword().length() < 6) {
            throw new BizException(ResultCode.PARAM_ERROR, "手机号必填，密码至少6位");
        }
        String role = req.getRole() == null ? "USER" : req.getRole();
        if (!REGISTERABLE.contains(role)) {
            throw new BizException(ResultCode.PARAM_ERROR, "不支持的注册角色");
        }
        Long cnt = userMapper.selectCount(new QueryWrapper<User>().eq("phone", req.getPhone()));
        if (cnt > 0) throw new BizException("该手机号已注册");

        User user = new User();
        user.setPhone(req.getPhone());
        user.setPasswordHash(encoder.encode(req.getPassword()));
        user.setNickname(req.getNickname() == null || req.getNickname().isBlank() ? "用户" + req.getPhone().substring(7) : req.getNickname());
        user.setRole(role);
        userMapper.insert(user);

        // 商户/骑手注册需管理员审核
        if ("MERCHANT".equals(role)) {
            Merchant m = new Merchant();
            m.setUserId(user.getId());
            m.setShopName(user.getNickname() + "的店铺");
            m.setCategoryId(1);
            m.setPhone(req.getPhone());
            m.setAddress("待完善");
            m.setLng(java.math.BigDecimal.ZERO);
            m.setLat(java.math.BigDecimal.ZERO);
            m.setAuditStatus(0);
            merchantMapper.insert(m);
        } else if ("RIDER".equals(role)) {
            Rider r = new Rider();
            r.setUserId(user.getId());
            r.setRealName(user.getNickname());
            r.setPhone(req.getPhone());
            r.setAuditStatus(0);
            riderMapper.insert(r);
        }
        return login(req.getPhone(), req.getPassword());
    }

    public Map<String, Object> login(String phone, String password) {
        return login(phone, password, false, null, null);
    }

    /**
     * 登录。
     * @param remember true = 「30 天免登录」，签发长期 refresh token；false = 默认短期
     */
    public Map<String, Object> login(String phone, String password, boolean remember) {
        return login(phone, password, remember, null, null);
    }

    /**
     * 安全登录：含账号维度失败次数锁定（5 次锁 10 分钟）与算术图形验证码校验（失败 ≥3 次或主动传入时校验）。
     */
    public Map<String, Object> login(String phone, String password, boolean remember,
                                     String captchaId, String captchaCode) {
        if (phone == null || phone.isBlank() || password == null || password.isBlank()) {
            throw new BizException(ResultCode.PARAM_ERROR, "请输入手机号和密码");
        }
        int failCount = getLoginFailCount(phone);
        if (failCount >= MAX_LOGIN_FAILS) {
            throw new BizException(ResultCode.TOO_MANY_REQUESTS, "密码连续错误次数过多，账号已临时锁定 10 分钟，请稍后再试");
        }
        boolean hasCaptchaInput = (captchaId != null && !captchaId.isBlank())
                || (captchaCode != null && !captchaCode.isBlank());
        if (failCount >= CAPTCHA_REQUIRED_FAILS || hasCaptchaInput) {
            verifyCaptcha(captchaId, captchaCode);
        }

        User user = userMapper.selectOne(new QueryWrapper<User>().eq("phone", phone));
        if (user == null || !encoder.matches(password, user.getPasswordHash())) {
            int nowFails = incrLoginFailCount(phone);
            if (nowFails >= MAX_LOGIN_FAILS) {
                throw new BizException(ResultCode.TOO_MANY_REQUESTS, "密码连续错误 5 次，账号已临时锁定 10 分钟");
            }
            if (nowFails >= CAPTCHA_REQUIRED_FAILS) {
                throw new BizException("手机号或密码错误（连续失败 " + nowFails + " 次，下次登录请输入图形验证码）");
            }
            throw new BizException("手机号或密码错误");
        }
        if (user.getStatus() == 0) throw new BizException("账号已被封禁，请联系平台");

        clearLoginFailCount(phone);

        String refreshToken = remember
                ? jwtUtil.genRefreshToken(user.getId(), user.getRole(), REMEMBER_REFRESH_DAYS)
                : jwtUtil.genRefreshToken(user.getId(), user.getRole());
        java.util.Date refreshExp = jwtUtil.expiration(refreshToken);

        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("accessToken", jwtUtil.genAccessToken(user.getId(), user.getRole()));
        resp.put("refreshToken", refreshToken);
        // 前端据此知道「免登录」到什么时候，不必自己解 JWT
        resp.put("refreshExpiresAt", refreshExp == null ? null : refreshExp.getTime());
        resp.put("remember", remember);
        resp.put("profile", buildProfile(user));
        return resp;
    }

    /** 生成轻量 SVG 算术验证码（零字体依赖，容器与本机均可直接渲染） */
    public Map<String, Object> generateCaptcha() {
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        int a = rnd.nextInt(1, 10);
        int b = rnd.nextInt(1, 10);
        boolean plus = rnd.nextBoolean();
        int x = plus ? a : Math.max(a, b);
        int y = plus ? b : Math.min(a, b);
        int ans = plus ? (x + y) : (x - y);
        String expr = x + (plus ? " + " : " - ") + y + " = ?";
        String captchaId = UUID.randomUUID().toString().replace("-", "");
        try {
            redis.opsForValue().set(PREFIX_CAPTCHA + captchaId, String.valueOf(ans), CAPTCHA_TTL);
        } catch (Exception e) {
            log.warn("写入验证码到 Redis 失败: {}", e.getMessage());
        }
        String svg = String.format(
                "<svg xmlns='http://www.w3.org/2000/svg' width='120' height='40' viewBox='0 0 120 40'>"
                        + "<rect width='120' height='40' rx='8' fill='#f4f6fb'/>"
                        + "<path d='M8 %d Q 60 %d 112 %d' stroke='#cbd5e1' stroke-width='1.5' fill='none'/>"
                        + "<path d='M12 %d Q 60 %d 108 %d' stroke='#e2e8f0' stroke-width='1.2' fill='none'/>"
                        + "<text x='60' y='26' text-anchor='middle' font-family='monospace,sans-serif' "
                        + "font-size='18' font-weight='700' fill='#1e293b' letter-spacing='1'>%s</text>"
                        + "</svg>",
                rnd.nextInt(6, 34), rnd.nextInt(4, 36), rnd.nextInt(6, 34),
                rnd.nextInt(6, 34), rnd.nextInt(4, 36), rnd.nextInt(6, 34),
                expr
        );
        String dataUrl = "data:image/svg+xml;base64,"
                + Base64.getEncoder().encodeToString(svg.getBytes(StandardCharsets.UTF_8));
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("captchaId", captchaId);
        out.put("image", dataUrl);
        out.put("expireSeconds", CAPTCHA_TTL.toSeconds());
        return out;
    }

    /** 主动登出：将当前 AccessToken 与 RefreshToken 写入黑名单 */
    public void logout(String accessToken, String refreshToken) {
        if (accessToken != null && !accessToken.isBlank()) {
            tokenBlacklistService.blacklist(accessToken, jwtUtil.expiration(accessToken));
        }
        if (refreshToken != null && !refreshToken.isBlank()) {
            tokenBlacklistService.blacklist(refreshToken, jwtUtil.expiration(refreshToken));
        }
    }

    /** 登录态安全修改密码：校验旧密码 → 更新哈希 → 吊销全端历史 Token */
    @Transactional
    public void changePassword(Long userId, String oldPassword, String newPassword, String currentAccessToken) {
        if (oldPassword == null || oldPassword.isBlank()
                || newPassword == null || newPassword.length() < 6) {
            throw new BizException(ResultCode.PARAM_ERROR, "请输入原密码，且新密码至少 6 位");
        }
        if (oldPassword.equals(newPassword)) {
            throw new BizException(ResultCode.PARAM_ERROR, "新密码不能与原密码相同");
        }
        User user = userMapper.selectById(userId);
        if (user == null || user.getStatus() == 0) {
            throw new BizException(ResultCode.UNAUTHORIZED, "账号不可用");
        }
        if (!encoder.matches(oldPassword, user.getPasswordHash())) {
            throw new BizException("原密码错误");
        }
        user.setPasswordHash(encoder.encode(newPassword));
        userMapper.updateById(user);
        tokenBlacklistService.revokeUserBeforeNow(userId);
        if (currentAccessToken != null && !currentAccessToken.isBlank()) {
            tokenBlacklistService.blacklist(currentAccessToken, jwtUtil.expiration(currentAccessToken));
        }
        clearLoginFailCount(user.getPhone());
    }

    public Map<String, Object> refresh(String refreshToken) {
        String[] parsed = jwtUtil.parse(refreshToken);
        if (parsed == null) throw new BizException(ResultCode.UNAUTHORIZED, "refreshToken无效");
        Long uid = Long.valueOf(parsed[0]);
        if (tokenBlacklistService.isBlacklisted(refreshToken)
                || tokenBlacklistService.isRevokedByPasswordChange(uid, jwtUtil.issuedAt(refreshToken))) {
            throw new BizException(ResultCode.UNAUTHORIZED, "登录凭证已失效，请重新登录");
        }
        // 硬过期：沿用旧凭证的原始到期时间，刷新只换新的 access token，不把总登录时长往后推
        java.util.Date expiresAt = jwtUtil.expiration(refreshToken);
        if (expiresAt == null || expiresAt.before(new java.util.Date())) {
            throw new BizException(ResultCode.UNAUTHORIZED, "登录已过期，请重新登录");
        }
        User user = userMapper.selectById(uid);
        if (user == null || user.getStatus() == 0) throw new BizException(ResultCode.UNAUTHORIZED, "账号不可用");
        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("accessToken", jwtUtil.genAccessToken(user.getId(), user.getRole()));
        resp.put("refreshToken", jwtUtil.genRefreshTokenUntil(user.getId(), user.getRole(), expiresAt));
        resp.put("refreshExpiresAt", expiresAt.getTime());
        return resp;
    }

    private void verifyCaptcha(String captchaId, String captchaCode) {
        if (captchaId == null || captchaId.isBlank() || captchaCode == null || captchaCode.isBlank()) {
            throw new BizException(ResultCode.PARAM_ERROR, "请输入图形验证码");
        }
        String key = PREFIX_CAPTCHA + captchaId;
        String expected;
        try {
            expected = redis.opsForValue().get(key);
            redis.delete(key); // 一次性消费，防重放
        } catch (Exception e) {
            log.warn("读取 Redis 验证码失败（降级放行）: {}", e.getMessage());
            return;
        }
        if (expected == null || !expected.equalsIgnoreCase(captchaCode.trim())) {
            throw new BizException(ResultCode.PARAM_ERROR, "图形验证码错误或已过期");
        }
    }

    private int getLoginFailCount(String phone) {
        try {
            String v = redis.opsForValue().get(PREFIX_LOGIN_FAIL + phone);
            return v == null ? 0 : Integer.parseInt(v);
        } catch (Exception e) {
            return 0;
        }
    }

    private int incrLoginFailCount(String phone) {
        try {
            String key = PREFIX_LOGIN_FAIL + phone;
            Long n = redis.opsForValue().increment(key);
            redis.expire(key, LOGIN_FAIL_TTL);
            return n == null ? 1 : n.intValue();
        } catch (Exception e) {
            return 1;
        }
    }

    private void clearLoginFailCount(String phone) {
        if (phone == null || phone.isBlank()) return;
        try {
            redis.delete(PREFIX_LOGIN_FAIL + phone);
        } catch (Exception ignored) {
        }
    }

    public Map<String, Object> me(Long userId) {
        User user = userMapper.selectById(userId);
        if (user == null) throw new BizException(ResultCode.UNAUTHORIZED, "用户不存在");
        return buildProfile(user);
    }

    private Map<String, Object> buildProfile(User user) {
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("userId", user.getId());
        p.put("phone", user.getPhone());
        p.put("nickname", user.getNickname());
        p.put("avatar", user.getAvatar());
        p.put("role", user.getRole());
        if ("MERCHANT".equals(user.getRole())) {
            Merchant m = merchantMapper.selectOne(new QueryWrapper<Merchant>().eq("user_id", user.getId()));
            p.put("merchantId", m == null ? null : m.getId());
            p.put("auditStatus", m == null ? null : m.getAuditStatus());
        } else if ("RIDER".equals(user.getRole())) {
            Rider r = riderMapper.selectOne(new QueryWrapper<Rider>().eq("user_id", user.getId()));
            p.put("riderId", r == null ? null : r.getId());
            p.put("auditStatus", r == null ? null : r.getAuditStatus());
        }
        return p;
    }
}
