package com.waimai.ai.tool.tools.order;

import com.waimai.ai.tool.annotation.AiParam;
import com.waimai.ai.tool.annotation.AiTool;
import com.waimai.ai.tool.dto.CardData;
import com.waimai.ai.tool.dto.ToolRequest;
import com.waimai.ai.tool.dto.ToolResponse;
import com.waimai.ai.tool.gateway.OrderGateway;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 查询订单详情工具
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class QueryOrderTool {

    private static final Map<String, String> STATUS_TEXT = Map.ofEntries(
        Map.entry("PENDING_PAYMENT", "待支付"),
        Map.entry("PAID", "已支付待接单"),
        Map.entry("ACCEPTED", "商家已接单备餐中"),
        Map.entry("WAITING_PICKUP", "备餐完成待取餐"),
        Map.entry("DELIVERING", "配送中"),
        Map.entry("DELIVERED", "已送达"),
        Map.entry("CANCELLED", "已取消"),
        Map.entry("REFUNDED", "已退款")
    );

    private final OrderGateway orderGateway;

    @AiTool(
        name = "query_order",
        description = "查询订单详情，包括订单状态、商品列表、配送信息、支付状态等。用于回答用户关于订单进度、配送情况、支付状态的询问。",
        requiredRoles = {"USER"},
        cardType = "order_detail",
        params = {
            @AiParam(name = "orderId", type = "integer", description = "订单 ID", required = true)
        }
    )
    public ToolResponse execute(ToolRequest request) {
        Long orderId = request.getLong("orderId");
        Long userId = request.getUserId();

        if (orderId == null) {
            return ToolResponse.error("缺少订单 ID", "INVALID_PARAMS");
        }

        log.info("查询订单: orderId={}, userId={}", orderId, userId);

        Map<String, Object> vo = orderGateway.detail(userId, orderId);

        // 卡片视图：整合商品/地址/骑手
        Map<String, Object> orderDetail = new HashMap<>();
        orderDetail.put("id", vo.get("id"));
        orderDetail.put("orderNo", vo.get("orderNo"));
        orderDetail.put("status", vo.get("status"));
        orderDetail.put("statusText", STATUS_TEXT.getOrDefault((String) vo.get("status"), String.valueOf(vo.get("status"))));
        orderDetail.put("merchantName", vo.getOrDefault("merchantName", ""));
        orderDetail.put("payAmount", vo.get("payAmount"));
        orderDetail.put("dishAmount", vo.get("dishAmount"));
        orderDetail.put("deliveryFee", vo.get("deliveryFee"));
        orderDetail.put("createdAt", vo.get("createdAt"));
        orderDetail.put("address", vo.get("address"));
        orderDetail.put("rider", vo.get("rider"));

        List<Map<String, Object>> items = new ArrayList<>();
        if (vo.get("items") instanceof List<?> raw) {
            for (Object o : raw) {
                if (o instanceof Map<?, ?> it) {
                    items.add(Map.of(
                        "name", String.valueOf(it.get("dishName")),
                        "quantity", it.get("quantity"),
                        "price", it.get("price")
                    ));
                }
            }
        }
        orderDetail.put("items", items);

        String statusText = (String) orderDetail.get("statusText");
        CardData card = CardData.builder()
            .cardType("order_detail")
            .title("订单 " + vo.getOrDefault("orderNo", "#" + orderId))
            .subtitle(statusText)
            .data(orderDetail)
            .actions(List.of(
                CardData.Action.builder()
                    .label("查看详情")
                    .url("/orders/" + orderId)
                    .style("primary")
                    .build(),
                CardData.Action.builder()
                    .label("申请退款")
                    .tool("apply_refund")
                    .args(Map.of("orderId", orderId))
                    .style("danger")
                    .confirmText("确定要申请退款吗？")
                    .build()
            ))
            .timestamp(System.currentTimeMillis())
            .build();

        return ToolResponse.success(orderDetail, card);
    }
}
