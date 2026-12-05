package com.waimai.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

/**
 * 计价与分账单元测试（对应 sys_config 默认参数：起步 3 元 / 1.5 元每公里 / 免费 1km / 商家抽成 10% / 骑手抽成 5%）。
 * 覆盖开题关键问题④「计价与分账口径统一」：三方之和必须等于实付，费率改动不影响既有快照。
 */
@ExtendWith(MockitoExtension.class)
class PricingServiceTest {

    @Mock
    private SysConfigService sysConfigService;

    private PricingService pricing;

    @BeforeEach
    void setUp() {
        pricing = new PricingService(sysConfigService);
        // 默认参数（与管理端 sys_config 初始值一致）；未被用例覆盖的 stub 用 lenient
        lenient().when(sysConfigService.getDouble(PricingService.KEY_RADIUS, 5.0)).thenReturn(5.0);
        lenient().when(sysConfigService.getDouble(PricingService.KEY_BASE_FEE, 3.0)).thenReturn(3.0);
        lenient().when(sysConfigService.getDouble(PricingService.KEY_PER_KM_FEE, 1.5)).thenReturn(1.5);
        lenient().when(sysConfigService.getDouble(PricingService.KEY_FREE_DISTANCE, 1.0)).thenReturn(1.0);
        lenient().when(sysConfigService.getDouble(PricingService.KEY_MAX_FEE, 15.0)).thenReturn(15.0);
        lenient().when(sysConfigService.getDouble(PricingService.KEY_MERCHANT_RATE, 0.1)).thenReturn(0.1);
        lenient().when(sysConfigService.getDouble(PricingService.KEY_RIDER_RATE, 0.05)).thenReturn(0.05);
    }

    /* ==================== 配送费阶梯 ==================== */

    @Test
    @DisplayName("免费距离内只收起步费：0.8km → 3.00")
    void deliveryFee_withinFreeDistance() {
        assertEquals("3.00", pricing.deliveryFee(0.8).toPlainString());
    }

    @Test
    @DisplayName("免费距离边界：恰好 1km → 3.00（不产生超距费）")
    void deliveryFee_atFreeBoundary() {
        assertEquals("3.00", pricing.deliveryFee(1.0).toPlainString());
    }

    @Test
    @DisplayName("超距计费：3km → 3 + (3-1)×1.5 = 6.00")
    void deliveryFee_beyondFreeDistance() {
        assertEquals("6.00", pricing.deliveryFee(3.0).toPlainString());
    }

    @Test
    @DisplayName("半公里四舍五入：2.3km → 3 + 1.3×1.5 = 4.95")
    void deliveryFee_fractional() {
        assertEquals("4.95", pricing.deliveryFee(2.3).toPlainString());
    }

    @Test
    @DisplayName("上限生效：max_fee=10 时 20km 也只收 10.00")
    void deliveryFee_capped() {
        when(sysConfigService.getDouble(PricingService.KEY_MAX_FEE, 15.0)).thenReturn(10.0);
        assertEquals("10.00", pricing.deliveryFee(20.0).toPlainString());
    }

    @Test
    @DisplayName("默认封顶 15 元生效：超长距离不会算出天价配送费")
    void deliveryFee_defaultCap() {
        assertEquals("15.00", pricing.deliveryFee(1893.3).toPlainString());
    }

    @Test
    @DisplayName("显式设上限为 0 表示不限制：20km → 31.50")
    void deliveryFee_noCap() {
        when(sysConfigService.getDouble(PricingService.KEY_MAX_FEE, 15.0)).thenReturn(0.0);
        assertEquals("31.50", pricing.deliveryFee(20.0).toPlainString());
    }

    @Test
    @DisplayName("负距离（异常输入）不产生负配送费")
    void deliveryFee_negativeDistance() {
        assertEquals("3.00", pricing.deliveryFee(-1.0).toPlainString());
    }

    /* ==================== 配送范围 ==================== */

    @Test
    @DisplayName("商家未设半径 → 用平台默认 5km")
    void radiusOf_fallbackToDefault() {
        assertEquals(5.0, pricing.radiusOf(null), 1e-9);
    }

    @Test
    @DisplayName("商家自定义半径优先（琶洲轻食 7km）")
    void radiusOf_merchantOverride() {
        assertEquals(7.0, pricing.radiusOf(new BigDecimal("7.00")), 1e-9);
    }

    @Test
    @DisplayName("半径越界被钳制：负数 → 0.5，超 20 → 20")
    void radiusOf_clamped() {
        assertEquals(0.5, pricing.radiusOf(new BigDecimal("-1")), 1e-9);
        assertEquals(20.0, pricing.radiusOf(new BigDecimal("99")), 1e-9);
    }

    @Test
    @DisplayName("地址缺坐标（distance=null）放行，避免文字地址永远下不了单")
    void inRange_nullDistance_passes() {
        assertTrue(pricing.inRange(null, null));
        assertTrue(pricing.inRange(new BigDecimal("1"), null));
    }

    @Test
    @DisplayName("范围判定：4.9km 内 / 5.1km 外；边界值 5.0 放行")
    void inRange_boundary() {
        BigDecimal r = new BigDecimal("5.00");
        assertTrue(pricing.inRange(r, 4.9));
        assertTrue(pricing.inRange(r, 5.0), "半径边界应放行（浮点容差）");
        assertFalse(pricing.inRange(r, 5.1));
    }

    /* ==================== 分账 ==================== */

    @Test
    @DisplayName("分账：三方之和 == 菜品+打包-优惠+配送费，平台用减法兜底零误差")
    void split_sumMatchesPayAmount() {
        PricingService.IncomeSplit s = pricing.split(
                bd("88.00"), bd("2.00"), bd("4.00"), bd("6.00"));
        // 营业额 = 88 + 2 - 4 = 86；商家 86×0.9 = 77.40；骑手 6×0.95 = 5.70
        assertEquals("86.00", s.merchantGross().toPlainString());
        assertEquals("77.40", s.merchantIncome().toPlainString());
        assertEquals("5.70", s.riderIncome().toPlainString());
        assertEquals("8.90", s.platformIncome().toPlainString());
        BigDecimal sum = s.merchantIncome().add(s.riderIncome()).add(s.platformIncome());
        assertEquals(0, sum.compareTo(s.merchantGross().add(bd("6.00"))), "三方之和必须等于营业额+配送费");
    }

    @Test
    @DisplayName("优惠由商家承担：discount 越大 merchantIncome 越小，骑手不受影响")
    void split_discountChargedToMerchant() {
        PricingService.IncomeSplit without = pricing.split(bd("100"), bd("0"), bd("0"), bd("6"));
        PricingService.IncomeSplit with = pricing.split(bd("100"), bd("0"), bd("20"), bd("6"));
        assertEquals(0, without.riderIncome().compareTo(with.riderIncome()));
        assertTrue(with.merchantIncome().doubleValue() < without.merchantIncome().doubleValue());
    }

    @Test
    @DisplayName("大额优惠把营业额打到负数时按 0 计（max 保护；数值相等，scale 可能为 0）")
    void split_negativeGrossClampedToZero() {
        PricingService.IncomeSplit s = pricing.split(bd("10"), bd("0"), bd("50"), bd("6"));
        assertEquals(0, s.merchantGross().compareTo(bd("0")), "营业额钳到 0");
        assertEquals("0.00", s.merchantIncome().toPlainString());
        // 平台兜底 = 0 + 6 - 0 - 5.70 = 0.30
        assertEquals("0.30", s.platformIncome().toPlainString());
    }

    @Test
    @DisplayName("null 费用按 0 处理：全空输入 → 营业额 0、骑手 0、平台 0")
    void split_nullSafe() {
        PricingService.IncomeSplit s = pricing.split(null, null, null, null);
        assertEquals("0.00", s.merchantIncome().toPlainString());
        assertEquals("0.00", s.riderIncome().toPlainString());
        assertEquals("0.00", s.platformIncome().toPlainString());
    }

    @Test
    @DisplayName("费率快照随 split 返回，落库后改 sys_config 不影响历史账目（开题关键问题④）")
    void split_ratesSnapshot() {
        PricingService.IncomeSplit s = pricing.split(bd("100"), bd("0"), bd("0"), bd("6"));
        assertEquals(0, s.merchantRate().compareTo(bd("0.1")));
        assertEquals(0, s.riderRate().compareTo(bd("0.05")));
    }

    private static BigDecimal bd(String v) {
        return new BigDecimal(v);
    }
}
