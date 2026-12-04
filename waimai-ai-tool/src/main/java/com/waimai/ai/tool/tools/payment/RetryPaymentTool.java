package com.waimai.ai.tool.tools.payment;

import com.waimai.ai.tool.annotation.AiParam;
import com.waimai.ai.tool.annotation.AiTool;
import com.waimai.ai.tool.dto.CardData;
import com.waimai.ai.tool.dto.ToolRequest;
import com.waimai.ai.tool.dto.ToolResponse;
import com.waimai.ai.tool.gateway.PaymentGateway;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 重新支付工具（订单超时或支付失败）
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RetryPaymentTool {

    private final PaymentGateway paymentGateway;

    @AiTool(
        name = "retry_payment",
        description = "重新发起订单支付。适用于订单超时、支付失败等场景。返回新的支付链接。",
        requiredRoles = {"USER"},
        cardType = "payment_qr_code",
        params = {
            @AiParam(name = "orderId", type = "integer", description = "需要重新支付的订单 ID", required = true)
        }
    )
    public ToolResponse execute(ToolRequest request) {
        Long orderId = request.getLong("orderId");
        Long userId = request.getUserId();

        if (orderId == null) {
            return ToolResponse.error("缺少订单 ID", "INVALID_PARAMS");
        }

        log.info("重新支付: orderId={}, userId={}", orderId, userId);

        Map<String, Object> payment = paymentGateway.retry(userId, orderId);

        Map<String, Object> view = new HashMap<>(payment);
        view.put("orderId", orderId);
        view.put("statusText", "待支付");

        CardData card = CardData.builder()
            .cardType("payment_qr_code")
            .title("支付订单")
            .subtitle("¥" + payment.getOrDefault("amount", ""))
            .data(Map.of(
                "orderId", orderId,
                "tradeNo", payment.getOrDefault("tradeNo", ""),
                "amount", payment.getOrDefault("amount", ""),
                "payUrl", payment.getOrDefault("payUrl", "")
            ))
            .actions(List.of(
                CardData.Action.builder()
                    .label("去支付")
                    .url(String.valueOf(payment.getOrDefault("payUrl", "/pay/" + orderId)))
                    .style("primary")
                    .build()
            ))
            .timestamp(System.currentTimeMillis())
            .build();

        return ToolResponse.success(view, card);
    }
}
