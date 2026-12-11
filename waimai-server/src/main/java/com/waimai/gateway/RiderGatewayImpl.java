package com.waimai.gateway;

import com.waimai.ai.tool.gateway.RiderGateway;
import com.waimai.common.exception.BizException;
import com.waimai.entity.Merchant;
import com.waimai.entity.Orders;
import com.waimai.entity.Rider;
import com.waimai.mapper.MerchantMapper;
import com.waimai.mapper.OrdersMapper;
import com.waimai.mapper.RiderMapper;
import com.waimai.service.NotificationService;
import com.waimai.service.OrderService;
import com.waimai.service.RiderService;
import com.waimai.service.TrackService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * RiderGateway 实现：对接 TrackService / RiderService / NotificationService
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RiderGatewayImpl implements RiderGateway {

    private final OrderService orderService;
    private final OrdersMapper ordersMapper;
    private final TrackService trackService;
    private final RiderService riderService;
    private final MerchantMapper merchantMapper;
    private final RiderMapper riderMapper;
    private final NotificationService notificationService;

    @Override
    public Map<String, Object> track(Long userId, Long orderId) {
        if (!orderService.canTrack(userId, orderId)) {
            throw new com.waimai.common.exception.BizException(
                    com.waimai.common.result.ResultCode.FORBIDDEN, "无权追踪该订单");
        }
        Orders order = ordersMapper.selectById(orderId);
        Map<String, Object> vo = new LinkedHashMap<>();
        vo.put("orderId", orderId);
        vo.put("orderNo", order.getOrderNo());
        vo.put("status", order.getStatus());

        Long riderId = order.getRiderId();
        if (riderId == null) {
            vo.put("riderAssigned", false);
            return vo;
        }
        vo.put("riderAssigned", true);
        // 骑手姓名/电话与实时位置、规划路线
        Map<String, Object> detail = orderService.detail(userId, orderId);
        @SuppressWarnings("unchecked")
        Map<String, Object> rider = (Map<String, Object>) detail.get("rider");
        if (rider != null) {
            vo.put("riderName", rider.get("realName"));
            vo.put("riderPhone", rider.get("phone"));
        }
        Map<String, Object> latest = trackService.latest(riderId);
        vo.put("riderLocation", latest);
        vo.put("route", riderService.getRoute(orderId));
        return vo;
    }

    @Override
    public Map<String, Object> urge(Long userId, Long orderId) {
        Orders order = orderService.requireOwned(orderId, userId);
        if (!java.util.Set.of("PAID", "ACCEPTED", "WAITING_PICKUP", "DELIVERING").contains(order.getStatus())) {
            throw new BizException("当前订单状态（" + order.getStatus() + "）暂不支持催单");
        }
        Merchant merchant = merchantMapper.selectById(order.getMerchantId());
        if (merchant == null) {
            throw new BizException("商家不存在");
        }
        notificationService.notify(merchant.getUserId(), "URGE",
                "用户催单提醒", "订单 " + order.getOrderNo() + " 的用户发起催单，请尽快出餐");
        if (order.getRiderId() != null) {
            Rider rider = riderMapper.selectById(order.getRiderId());
            if (rider != null && rider.getUserId() != null) {
                notificationService.notify(rider.getUserId(), "URGE",
                        "顾客催单提醒", "您配送的订单 " + order.getOrderNo() + " 顾客正在催单，请注意时效");
            }
        }
        log.info("[AI工具] 催单 userId={}, orderId={}", userId, orderId);
        return Map.of("orderId", orderId, "orderNo", order.getOrderNo(), "urged", true);
    }
}
