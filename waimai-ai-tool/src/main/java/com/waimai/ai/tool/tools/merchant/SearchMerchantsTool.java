package com.waimai.ai.tool.tools.merchant;

import com.waimai.ai.tool.annotation.AiParam;
import com.waimai.ai.tool.annotation.AiTool;
import com.waimai.ai.tool.dto.CardData;
import com.waimai.ai.tool.dto.ToolRequest;
import com.waimai.ai.tool.dto.ToolResponse;
import com.waimai.ai.tool.gateway.MerchantGateway;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 搜索商户工具
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SearchMerchantsTool {

    private final MerchantGateway merchantGateway;

    @AiTool(
        name = "search_merchants",
        description = "根据用户位置和关键词搜索附近的商户。可按距离、评分排序。返回商户列表及配送信息。",
        requiredRoles = {},
        cardType = "merchant_list",
        params = {
            @AiParam(name = "keyword", type = "string", description = "搜索关键词，如菜名或店名，可为空", required = false),
            @AiParam(name = "lat", type = "number", description = "用户纬度，不传则不按距离过滤", required = false),
            @AiParam(name = "lng", type = "number", description = "用户经度，不传则不按距离过滤", required = false),
            @AiParam(name = "sortType", type = "string", description = "排序方式：distance(距离)/rating(评分)/sales(销量)，默认综合排序", required = false)
        }
    )
    public ToolResponse execute(ToolRequest request) {
        Double lat = request.getDouble("lat");
        Double lng = request.getDouble("lng");
        String keyword = request.getString("keyword");
        String sortType = request.getString("sortType");

        // 坐标为可选参数：未提供时用默认位置，Map.of/String.format 均不接受 null
        double dLat = lat != null ? lat : 23.1291;
        double dLng = lng != null ? lng : 113.2644;

        log.info("搜索商户: lat={}, lng={}, keyword={}, sort={}", dLat, dLng, keyword, sortType);

        Map<String, Object> page = merchantGateway.search(dLng, dLat, keyword, sortType, 1, 10);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> records = (List<Map<String, Object>>) page.getOrDefault("records", List.of());

        List<Map<String, Object>> brief = new ArrayList<>();
        for (Map<String, Object> m : records) {
            Map<String, Object> item = new HashMap<>();
            item.put("id", m.get("id"));
            item.put("name", m.get("shopName"));
            item.put("logo", m.get("logo"));
            item.put("rating", m.get("rating"));
            item.put("monthlySales", m.get("monthlySales"));
            item.put("deliveryFee", m.get("deliveryFee"));
            item.put("minOrderAmount", m.get("minOrderAmount"));
            item.put("distanceKm", m.get("distanceKm"));
            item.put("inRange", m.get("inRange"));
            item.put("openStatus", m.get("openStatus"));
            brief.add(item);
        }

        CardData card = CardData.builder()
            .cardType("merchant_list")
            .title(keyword != null && !keyword.isBlank() ? "搜索: " + keyword : "附近商户")
            .subtitle(String.format("找到 %d 家商户", brief.size()))
            .data(Map.of("merchants", brief, "userLocation", Map.of("lat", dLat, "lng", dLng)))
            .timestamp(System.currentTimeMillis())
            .build();

        return ToolResponse.success(Map.of("total", brief.size(), "merchants", brief), card);
    }
}
