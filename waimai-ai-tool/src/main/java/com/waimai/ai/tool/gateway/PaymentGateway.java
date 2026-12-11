package com.waimai.ai.tool.gateway;

import java.util.Map;

/**
 * 支付业务网关（SPI）
 * <p>由 waimai-server 提供实现并注入。
 */
public interface PaymentGateway {

    /** 按订单查最近一笔支付：{tradeNo, status, orderNo, channel, amount, payTime, failReason} */
    Map<String, Object> byOrder(Long userId, Long orderId);

    /** 按交易号查支付单，字段同上 */
    Map<String, Object> byTradeNo(String tradeNo);

    /** 带用户归属校验的按交易号查询（防越权查他人支付流水） */
    default Map<String, Object> byTradeNo(Long userId, String tradeNo) {
        return byTradeNo(tradeNo);
    }

    /** 重新发起支付（幂等复用 CREATED 支付单），返回含 tradeNo / payUrl */
    Map<String, Object> retry(Long userId, Long orderId);
}
