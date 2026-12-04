package com.waimai.ai.tool.gateway;

import java.util.Map;

/**
 * 订单业务网关（SPI）
 * <p>由 waimai-server 提供实现并注入；归属校验（订单是否属于该用户）由实现方保证。
 */
public interface OrderGateway {

    /** 用户订单分页列表，元素含 orderNo/status/payAmount/merchantName/items 摘要等 */
    Map<String, Object> myOrders(Long userId, String status, int page, int size);

    /** 订单详情：含 items / statusLogs / merchantName / address / rider */
    Map<String, Object> detail(Long userId, Long orderId);

    /** 用户取消订单（仅 PENDING_PAYMENT / PAID 且商家未接单可取消；PAID 取消即退款） */
    Map<String, Object> cancel(Long userId, Long orderId, String reason);

    /**
     * 申请退款：未支付走取消；已支付未接单取消并退款；
     * 商家已接单后抛出异常（需人工联系商家），由工具层转为友好提示。
     */
    Map<String, Object> refund(Long userId, Long orderId, String reason);
}
