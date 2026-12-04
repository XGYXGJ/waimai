package com.waimai.ai.tool.tools.rider;

import com.waimai.ai.tool.annotation.AiParam;
import com.waimai.ai.tool.annotation.AiTool;
import com.waimai.ai.tool.dto.ToolRequest;
import com.waimai.ai.tool.dto.ToolResponse;
import com.waimai.ai.tool.gateway.RiderGateway;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * 催单工具
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class NotifyRiderTool {

    private final RiderGateway riderGateway;

    @AiTool(
        name = "notify_rider",
        description = "催单。向商家发送催单通知，加急出餐与配送。",
        requiredRoles = {"USER"},
        requiresConfirmation = true,
        params = {
            @AiParam(name = "orderId", type = "integer", description = "要催单的订单 ID", required = true)
        }
    )
    public ToolResponse execute(ToolRequest request) {
        Long orderId = request.getLong("orderId");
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
                .data(Map.of("confirmText", "确定要催单吗？商家会优先处理该订单。"))
                .build();
        }

        log.info("催单: orderId={}, userId={}", orderId, userId);

        Map<String, Object> result = riderGateway.urge(userId, orderId);

        return ToolResponse.success(Map.of(
            "orderId", result.get("orderId"),
            "orderNo", result.getOrDefault("orderNo", ""),
            "status", "NOTIFIED",
            "message", "催单消息已发送给商家"
        ));
    }
}
