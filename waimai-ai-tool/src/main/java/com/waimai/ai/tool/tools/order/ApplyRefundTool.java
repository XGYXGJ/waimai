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

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 申请退款工具
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ApplyRefundTool {

    private final OrderGateway orderGateway;

    @AiTool(
        name = "apply_refund",
        description = "为订单申请退款。需要提供退款原因。用于处理用户的退款请求。",
        requiredRoles = {"USER"},
        requiresConfirmation = true,
        cardType = "refund_form",
        params = {
            @AiParam(name = "orderId", type = "integer", description = "要退款的订单 ID", required = true),
            @AiParam(name = "reason", type = "string", description = "退款原因；不提供时返回退款表单让用户填写", required = false)
        }
    )
    public ToolResponse execute(ToolRequest request) {
        Long orderId = request.getLong("orderId");
        String reason = request.getString("reason");
        Long userId = request.getUserId();

        if (orderId == null) {
            return ToolResponse.error("缺少订单 ID", "INVALID_PARAMS");
        }

        // 没有原因时先返回表单卡片让用户填写
        if (reason == null || reason.isBlank()) {
            return showRefundForm(orderId);
        }

        log.info("申请退款: orderId={}, userId={}, reason={}", orderId, userId, reason);

        Map<String, Object> vo = orderGateway.refund(userId, orderId, reason);

        Map<String, Object> result = new HashMap<>();
        result.put("orderId", vo.get("id"));
        result.put("orderNo", vo.get("orderNo"));
        result.put("status", vo.get("status"));
        result.put("refundAmount", "REFUNDED".equals(vo.get("status")) ? vo.get("payAmount") : 0);
        result.put("reason", reason);

        CardData card = CardData.builder()
            .cardType("refund_detail")
            .title("退款处理完成")
            .subtitle("退款将原路退回支付账户")
            .data(result)
            .actions(List.of(
                CardData.Action.builder()
                    .label("查看订单")
                    .url("/orders/" + orderId)
                    .build()
            ))
            .timestamp(System.currentTimeMillis())
            .build();

        return ToolResponse.success(result, card);
    }

    /**
     * 显示退款表单
     */
    private ToolResponse showRefundForm(Long orderId) {
        CardData card = CardData.builder()
            .cardType("refund_form")
            .title("申请退款")
            .data(Map.of(
                "orderId", orderId,
                "refundReasons", List.of("商品质量问题", "送错商品", "配送超时", "不想要了", "其他原因")
            ))
            .timestamp(System.currentTimeMillis())
            .build();

        return ToolResponse.builder()
            .success(true)
            .message("请选择退款原因")
            .card(card)
            .build();
    }
}
