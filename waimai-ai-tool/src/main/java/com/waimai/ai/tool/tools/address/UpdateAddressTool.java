package com.waimai.ai.tool.tools.address;

import com.waimai.ai.tool.annotation.AiParam;
import com.waimai.ai.tool.annotation.AiTool;
import com.waimai.ai.tool.dto.CardData;
import com.waimai.ai.tool.dto.ToolRequest;
import com.waimai.ai.tool.dto.ToolResponse;
import com.waimai.ai.tool.gateway.AddressGateway;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 更新收货地址工具
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class UpdateAddressTool {

    private final AddressGateway addressGateway;

    @AiTool(
        name = "update_address",
        description = "更新用户的收货地址。需要提供地址详细信息。",
        requiredRoles = {"USER"},
        requiresConfirmation = true,
        cardType = "address_form",
        params = {
            @AiParam(name = "addressId", type = "integer", description = "要更新的收货地址 ID", required = true),
            @AiParam(name = "address", type = "object", description = "新的地址信息，包含 contact（收货人）、phone（电话）、detail（详细地址）；不提供时返回编辑表单", required = false)
        }
    )
    public ToolResponse execute(ToolRequest request) {
        Long addressId = request.getLong("addressId");
        Long userId = request.getUserId();

        @SuppressWarnings("unchecked")
        Map<String, Object> addressData = (Map<String, Object>) request.getArgs().get("address");

        if (addressId == null) {
            return showAddressForm(null);
        }
        if (addressData == null) {
            return showAddressForm(addressId);
        }

        log.info("更新地址: addressId={}, userId={}", addressId, userId);

        Map<String, Object> updated = addressGateway.update(userId, addressId, addressData);

        Map<String, Object> result = new HashMap<>();
        result.put("addressId", updated.get("addressId"));
        result.put("contact", updated.get("contact"));
        result.put("phone", updated.get("phone"));
        result.put("address", updated.get("detail"));
        result.put("updatedAt", System.currentTimeMillis());

        return ToolResponse.success(result);
    }

    /**
     * 显示地址表单
     */
    private ToolResponse showAddressForm(Long addressId) {
        CardData card = CardData.builder()
            .cardType("address_form")
            .title("编辑地址")
            .data(Map.of(
                "addressId", addressId == null ? 0L : addressId,
                "formFields", List.of(
                    Map.of("name", "contact", "label", "收货人", "placeholder", "请输入收货人姓名", "required", true),
                    Map.of("name", "phone", "label", "电话", "placeholder", "请输入手机号", "required", true),
                    Map.of("name", "detail", "label", "详细地址", "placeholder", "请输入详细地址", "required", true)
                )
            ))
            .timestamp(System.currentTimeMillis())
            .build();

        return ToolResponse.builder()
            .success(true)
            .message("请填写地址信息")
            .card(card)
            .build();
    }
}
