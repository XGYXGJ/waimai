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
import java.util.Map;

/**
 * 查询支付状态工具
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class QueryPaymentTool {

    private static final Map<String, String> STATUS_TEXT = Map.of(
        "CREATED", "待支付",
        "SUCCESS", "已支付",
        "FAILED", "支付失败",
        "CLOSED", "已关闭",
        "REFUNDED", "已退款"
    );

    private final PaymentGateway paymentGateway;

    @AiTool(
        name = "query_payment",
        description = "查询支付单的状态。返回支付是否成功、交易号、支付时间等信息。",
        requiredRoles = {"USER"},
        cardType = "payment_detail",
        params = {
            @AiParam(name = "tradeNo", type = "string", description = "支付交易号", required = true)
        }
    )
    public ToolResponse execute(ToolRequest request) {
        String tradeNo = request.getString("tradeNo");
        Long userId = request.getUserId();

        if (tradeNo == null || tradeNo.isBlank()) {
            return ToolResponse.error("缺少交易号", "INVALID_PARAMS");
        }

        log.info("查询支付: tradeNo={}, userId={}", tradeNo, userId);

        Map<String, Object> payment = paymentGateway.byTradeNo(userId, tradeNo);

        Map<String, Object> view = new HashMap<>(payment);
        view.put("statusText", STATUS_TEXT.getOrDefault((String) payment.get("status"),
                String.valueOf(payment.get("status"))));

        CardData card = CardData.builder()
            .cardType("payment_detail")
            .title("支付详情")
            .subtitle("¥" + payment.getOrDefault("amount", "") + " · " + view.get("statusText"))
            .data(view)
            .timestamp(System.currentTimeMillis())
            .build();

        return ToolResponse.success(view, card);
    }
}
