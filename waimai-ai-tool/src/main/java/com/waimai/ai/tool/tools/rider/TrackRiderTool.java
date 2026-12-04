package com.waimai.ai.tool.tools.rider;

import com.waimai.ai.tool.annotation.AiParam;
import com.waimai.ai.tool.annotation.AiTool;
import com.waimai.ai.tool.dto.CardData;
import com.waimai.ai.tool.dto.ToolRequest;
import com.waimai.ai.tool.dto.ToolResponse;
import com.waimai.ai.tool.gateway.RiderGateway;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 追踪骑手位置工具
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class TrackRiderTool {

    private final RiderGateway riderGateway;

    @AiTool(
        name = "track_rider",
        description = "追踪骑手实时位置。显示骑手当前位置、距离、预计送达时间等信息。骑手尚未接单时返回当前订单状态。",
        requiredRoles = {"USER"},
        cardType = "rider_track_map",
        params = {
            @AiParam(name = "orderId", type = "integer", description = "要追踪骑手的订单 ID", required = true)
        }
    )
    public ToolResponse execute(ToolRequest request) {
        Long orderId = request.getLong("orderId");
        Long userId = request.getUserId();

        if (orderId == null) {
            return ToolResponse.error("缺少订单 ID", "INVALID_PARAMS");
        }

        log.info("追踪骑手: orderId={}, userId={}", orderId, userId);

        Map<String, Object> tracking = riderGateway.track(userId, orderId);

        CardData card = CardData.builder()
            .cardType("rider_track_map")
            .title("骑手追踪")
            .subtitle(Boolean.TRUE.equals(tracking.get("riderAssigned"))
                    ? "订单 " + tracking.getOrDefault("orderNo", "") + " 配送中"
                    : "骑手尚未接单 · 订单状态 " + tracking.getOrDefault("status", ""))
            .data(tracking)
            .actions(List.of(
                CardData.Action.builder()
                    .label("查看地图")
                    .url(String.format("/orders/%d/track", orderId))
                    .style("primary")
                    .build()
            ))
            .timestamp(System.currentTimeMillis())
            .build();

        return ToolResponse.success(tracking, card);
    }
}
