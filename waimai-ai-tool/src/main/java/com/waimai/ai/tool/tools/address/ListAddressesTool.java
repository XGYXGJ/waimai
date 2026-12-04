package com.waimai.ai.tool.tools.address;

import com.waimai.ai.tool.annotation.AiTool;
import com.waimai.ai.tool.dto.CardData;
import com.waimai.ai.tool.dto.ToolRequest;
import com.waimai.ai.tool.dto.ToolResponse;
import com.waimai.ai.tool.gateway.AddressGateway;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 查询我的地址列表工具
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ListAddressesTool {

    private final AddressGateway addressGateway;

    @AiTool(
        name = "list_addresses",
        description = "查询当前用户的所有收货地址。返回地址列表，包括收货人、电话、详细地址等信息。",
        requiredRoles = {"USER"},
        cardType = "address_list"
    )
    public ToolResponse execute(ToolRequest request) {
        Long userId = request.getUserId();

        log.info("查询地址列表: userId={}", userId);

        List<Map<String, Object>> addresses = addressGateway.listByUser(userId);
        List<Map<String, Object>> brief = new ArrayList<>();
        for (Map<String, Object> a : addresses) {
            Map<String, Object> m = new HashMap<>();
            m.put("id", a.get("id"));
            m.put("contactName", a.getOrDefault("contact", ""));
            m.put("phone", a.getOrDefault("phone", ""));
            m.put("address", a.getOrDefault("fullAddress", ""));
            m.put("tag", a.getOrDefault("tag", ""));
            m.put("isDefault", Boolean.TRUE.equals(a.get("isDefault")));
            brief.add(m);
        }

        CardData card = CardData.builder()
            .cardType("address_list")
            .title("我的地址")
            .subtitle(String.format("%d 个地址", brief.size()))
            .data(Map.of("addresses", brief))
            .actions(List.of(
                CardData.Action.builder()
                    .label("管理收货地址")
                    .url("/address")
                    .style("primary")
                    .build()
            ))
            .timestamp(System.currentTimeMillis())
            .build();

        return ToolResponse.success(Map.of("total", brief.size(), "addresses", brief), card);
    }
}
