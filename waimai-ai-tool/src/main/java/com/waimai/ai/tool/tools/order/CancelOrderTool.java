package com.waimai.ai.tool.tools.order;

import com.waimai.ai.tool.annotation.AiParam;
import com.waimai.ai.tool.annotation.AiTool;
import com.waimai.ai.tool.dto.ToolRequest;
import com.waimai.ai.tool.dto.ToolResponse;
import com.waimai.ai.tool.gateway.OrderGateway;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;

/**
 * 取消订单工具
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CancelOrderTool {

    private final OrderGateway orderGateway;

    @AiTool(
        name = "cancel_order",
        description = "取消订单。仅限未支付或已支付但商家未接单的订单可以取消；已支付取消会自动原路退款。",
        requiredRoles = {"USER"},
        requiresConfirmation = true,
        params = {
            @AiParam(name = "orderId", type = "integer", description = "要取消的订单 ID", required = true),
            @AiParam(name = "reason", type = "string", description = "取消原因", required = false)
        }
    )
    public ToolResponse execute(ToolRequest request) {
        Long orderId = request.getLong("orderId");
        String reason = request.getString("reason");
        Long userId = request.getUserId();

        if (orderId == null) {
            return ToolResponse.error("缺少订单 ID", "INVALID_PARAMS");
        }

        // 高风险操作二次确认（ToolExecutor 也有同口径拦截，这里双保险）
        if (!Boolean.TRUE.equals(request.getConfirmed())) {
            return ToolResponse.builder()
                .success(false)
                .message("此操作需要用户确认")
                .errorCode("REQUIRES_CONFIRMATION")
                .data(Map.of("confirmText", "确定要取消订单 " + orderId + " 吗？"))
                .build();
        }

        log.info("取消订单: orderId={}, userId={}, reason={}", orderId, userId, reason);

        Map<String, Object> vo = orderGateway.cancel(userId, orderId, reason);

        Map<String, Object> result = new HashMap<>();
        result.put("orderId", vo.get("id"));
        result.put("orderNo", vo.get("orderNo"));
        result.put("status", vo.get("status"));
        result.put("cancelReason", vo.getOrDefault("cancelReason", reason));
        result.put("refundAmount", "PAID".equals(vo.get("status")) || "REFUNDED".equals(vo.get("status"))
                ? vo.get("payAmount") : 0);

        return ToolResponse.success(result);
    }
}
