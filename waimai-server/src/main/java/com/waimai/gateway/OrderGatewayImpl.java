package com.waimai.gateway;

import com.waimai.ai.tool.gateway.OrderGateway;
import com.waimai.common.exception.BizException;
import com.waimai.entity.OrderItem;
import com.waimai.service.OrderService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * OrderGateway 实现：对接 OrderService
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OrderGatewayImpl implements OrderGateway {

    private final OrderService orderService;

    @Override
    public Map<String, Object> myOrders(Long userId, String status, int page, int size) {
        Map<String, Object> pageData = new LinkedHashMap<>(orderService.myOrders(userId, status, page, size));
        Object rawRecords = pageData.get("records");
        if (rawRecords instanceof List<?> list) {
            List<Map<String, Object>> normalized = new ArrayList<>(list.size());
            for (Object entry : list) {
                if (entry instanceof Map<?, ?> m) {
                    @SuppressWarnings("unchecked")
                    Map<String, Object> copy = new LinkedHashMap<>((Map<String, Object>) m);
                    normalizeItems(copy);
                    normalized.add(copy);
                }
            }
            pageData.put("records", normalized);
        }
        return pageData;
    }

    @Override
    public Map<String, Object> detail(Long userId, Long orderId) {
        Map<String, Object> vo = new LinkedHashMap<>(orderService.detail(userId, orderId));
        normalizeItems(vo);
        return vo;
    }

    @Override
    public Map<String, Object> cancel(Long userId, Long orderId, String reason) {
        orderService.requireOwned(orderId, userId);
        orderService.cancelByUser(userId, orderId, reason);
        log.info("[AI工具] 用户取消订单 userId={}, orderId={}, reason={}", userId, orderId, reason);
        return detail(userId, orderId);
    }

    @Override
    public Map<String, Object> refund(Long userId, Long orderId, String reason) {
        Map<String, Object> detail = detail(userId, orderId);
        Object status = detail.get("status");
        // 未支付：取消即可；已支付未接单：取消并自动退款；已接单/出餐/配送中：超出自助范围
        if ("PENDING_PAYMENT".equals(status) || "PAID".equals(status)) {
            return cancel(userId, orderId, reason == null ? "用户申请退款" : reason);
        }
        throw new BizException("该订单当前状态（" + status + "）不支持自助退款，请联系商家处理");
    }

    /**
     * OrderService 返回的 items 是 {@link OrderItem} 实体，而 waimai-ai-tool 不依赖 server 实体类，
     * 统一转为纯 Map 列表，避免工具层 {@code instanceof Map} 判断失效导致商品列表为空。
     */
    private void normalizeItems(Map<String, Object> vo) {
        Object raw = vo.get("items");
        if (!(raw instanceof List<?> list)) {
            return;
        }
        List<Map<String, Object>> mapped = new ArrayList<>(list.size());
        for (Object o : list) {
            if (o instanceof OrderItem oi) {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("dishId", oi.getDishId());
                item.put("dishName", oi.getDishName());
                item.put("image", oi.getImage());
                item.put("price", oi.getPrice());
                item.put("quantity", oi.getQuantity());
                item.put("specText", oi.getSpecText());
                mapped.add(item);
            } else if (o instanceof Map<?, ?> m) {
                @SuppressWarnings("unchecked")
                Map<String, Object> copy = new LinkedHashMap<>((Map<String, Object>) m);
                mapped.add(copy);
            }
        }
        vo.put("items", mapped);
    }
}
