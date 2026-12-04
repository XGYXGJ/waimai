package com.waimai.ai.tool.gateway;

import java.util.Map;

/**
 * 骑手业务网关（SPI）
 * <p>由 waimai-server 提供实现并注入。
 */
public interface RiderGateway {

    /**
     * 追踪订单骑手：{orderNo, status, riderAssigned, riderName, riderPhone,
     * riderLocation: {lng, lat, ...}, route: {points, source}}
     * <p>仅订单本人可查；未接单时 riderAssigned=false。
     */
    Map<String, Object> track(Long userId, Long orderId);

    /** 催单：校验订单归属后向商家发送通知，返回 {orderId, orderNo, urged} */
    Map<String, Object> urge(Long userId, Long orderId);
}
