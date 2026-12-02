package com.waimai.client;

import com.waimai.common.util.OrderNoUtil;
import com.waimai.entity.Payment;
import com.waimai.service.SysConfigService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

/**
 * 模拟支付网关单元测试：流水号生成 / 收银台地址 / 失败率开关 / 退款口径。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class MockPaymentClientTest {

    @Mock
    private SysConfigService sysConfigService;
    @Mock
    private OrderNoUtil orderNoUtil;

    private MockPaymentClient client;

    @BeforeEach
    void setUp() {
        client = new MockPaymentClient(sysConfigService, orderNoUtil);
        when(sysConfigService.getDouble("pay.mock.fail_rate", 0)).thenReturn(0.0);
        when(sysConfigService.get("pay.cashier.base_url")).thenReturn("");
        when(orderNoUtil.next()).thenReturn("20261201123456000001");
    }

    @Test
    @DisplayName("预下单：流水号 MOCK 前缀 + 全局唯一（Redis 序列）")
    void precreate_tradeNoFormat() {
        String tradeNo = client.precreate(new Payment());
        assertTrue(tradeNo.startsWith("MOCK"));
        assertTrue(tradeNo.endsWith("20261201123456000001"));
    }

    @Test
    @DisplayName("payUrl：默认拼局域网 IP + 用户端 5173 端口收银台路由")
    void payUrl_defaultLanIp() {
        String url = client.payUrl("MOCK123");
        assertTrue(url.startsWith("http://"));
        assertTrue(url.contains(":5173"));
        assertTrue(url.endsWith("/pay/cashier/MOCK123"));
    }

    @Test
    @DisplayName("payUrl：sys_config base_url 优先（部署服务器后配固定域名），多余斜杠被规整")
    void payUrl_baseUrlOverride() {
        when(sysConfigService.get("pay.cashier.base_url")).thenReturn("http://demo.example.com/");
        assertEquals("http://demo.example.com/pay/cashier/MOCK123", client.payUrl("MOCK123"));
    }

    @Test
    @DisplayName("验签：fail_rate=0 恒成功")
    void verifyNotify_alwaysPassWhenRateZero() {
        for (int i = 0; i < 20; i++) {
            assertTrue(client.verifyNotify("MOCK123", null));
        }
    }

    @Test
    @DisplayName("验签：fail_rate=1 恒失败（演示支付异常分支）")
    void verifyNotify_alwaysFailWhenRateOne() {
        when(sysConfigService.getDouble("pay.mock.fail_rate", 0)).thenReturn(1.0);
        for (int i = 0; i < 20; i++) {
            assertFalse(client.verifyNotify("MOCK123", null));
        }
    }

    @Test
    @DisplayName("验签：fail_rate=0.5 时成功与失败都会出现（统计性断言）")
    void verifyNotify_mixedAtHalfRate() {
        when(sysConfigService.getDouble("pay.mock.fail_rate", 0)).thenReturn(0.5);
        int pass = 0;
        for (int i = 0; i < 100; i++) {
            if (client.verifyNotify("MOCK123", null)) pass++;
        }
        assertTrue(pass > 20 && pass < 80, "100 次中成功 " + pass + " 次，应落在 20~80 之间");
    }

    @Test
    @DisplayName("退款：Mock 恒成功，退款单号 = RF + 原流水号")
    void refund_convention() {
        Payment p = new Payment();
        p.setTradeNo("MOCK123");
        p.setAmount(new java.math.BigDecimal("39.00"));
        PaymentClient.RefundResult r = client.refund(p);
        assertTrue(r.success());
        assertEquals("RFMOCK123", r.refundNo());
    }
}
