package com.waimai.client;

import com.waimai.entity.Payment;

/**
 * 支付网关适配器：隔离不同支付渠道的差异。
 * 当前实现为 {@link MockPaymentClient}（本地模拟网关）；
 * 将来接入支付宝/微信时新增对应实现类即可，订单主流程零改动。
 */
public interface PaymentClient {

    /**
     * 预下单：向网关申请支付流水号。
     */
    String precreate(Payment payment);

    /**
     * 收银台地址（扫码 URL）。与流水号分离：同一支付单幂等复用时按既有流水号重新生成地址。
     */
    String payUrl(String tradeNo);

    /**
     * 验签并确认支付结果（对应真实网关的异步通知验签）。
     * Mock 实现按 pay.mock.fail_rate 概率失败，用于演示支付异常分支。
     */
    boolean verifyNotify(String tradeNo, String sign);

    /**
     * 退款（Mock 恒成功，真实渠道需对接退款 API）。
     */
    RefundResult refund(Payment payment);

    /** 退款结果 */
    record RefundResult(boolean success, String refundNo, String message) {}
}
