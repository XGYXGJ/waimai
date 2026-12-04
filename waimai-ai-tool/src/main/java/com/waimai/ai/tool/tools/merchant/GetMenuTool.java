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

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 获取商户菜单工具
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class GetMenuTool {

    private final MerchantGateway merchantGateway;

    @AiTool(
        name = "get_menu",
        description = "获取商户的菜单列表，包括菜品名称、价格、分类、库存状态等信息。用于用户浏览和选择菜品。",
        requiredRoles = {},
        cardType = "dish_list",
        params = {
            @AiParam(name = "merchantId", type = "integer", description = "商户 ID", required = true),
            @AiParam(name = "categoryId", type = "integer", description = "菜品分类 ID，不传则返回全部分类", required = false)
        }
    )
    public ToolResponse execute(ToolRequest request) {
        Long merchantId = request.getLong("merchantId");
        Long categoryId = request.getLong("categoryId");

        if (merchantId == null) {
            return ToolResponse.error("缺少商户 ID，请先选择商家", "INVALID_PARAMS");
        }

        log.info("获取菜单: merchantId={}, categoryId={}", merchantId, categoryId);

        Map<String, Object> menu = merchantGateway.menu(merchantId, categoryId);

        CardData card = CardData.builder()
            .cardType("dish_list")
            .title(menu.getOrDefault("merchantName", "商家") + " 菜单")
            .data(Map.of(
                "merchantId", merchantId,
                "categories", menu.getOrDefault("categories", List.of()),
                "dishes", menu.getOrDefault("dishes", List.of())
            ))
            .actions(List.of(
                CardData.Action.builder()
                    .label("进入商家")
                    .url("/merchant/" + merchantId)
                    .style("primary")
                    .build()
            ))
            .timestamp(System.currentTimeMillis())
            .build();

        return ToolResponse.success(menu, card);
    }
}
