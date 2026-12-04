package com.waimai.gateway;

import com.waimai.ai.tool.gateway.MerchantGateway;
import com.waimai.entity.Dish;
import com.waimai.entity.DishCategory;
import com.waimai.service.MerchantService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * MerchantGateway 实现：对接 MerchantService
 */
@Component
@RequiredArgsConstructor
public class MerchantGatewayImpl implements MerchantGateway {

    private final MerchantService merchantService;

    @Override
    public Map<String, Object> search(Double lng, Double lat, String keyword, String sortType,
                                      int page, int size) {
        return merchantService.list(lng, lat, null, keyword, sortType, page, size);
    }

    @Override
    public Map<String, Object> detail(Long merchantId) {
        return merchantService.detail(merchantId);
    }

    /**
     * 菜单视图：基于 detail()，可选按分类过滤
     */
    @Override
    public Map<String, Object> menu(Long merchantId, Long categoryId) {
        Map<String, Object> vo = merchantService.detail(merchantId);
        @SuppressWarnings("unchecked")
        List<DishCategory> cats = (List<DishCategory>) vo.getOrDefault("categories", List.of());
        @SuppressWarnings("unchecked")
        List<Dish> dishes = (List<Dish>) vo.getOrDefault("dishes", List.of());

        Map<Long, String> catNames = new LinkedHashMap<>();
        List<Map<String, Object>> catList = new ArrayList<>();
        for (DishCategory c : cats) {
            catNames.put(c.getId(), c.getName());
            catList.add(Map.of("id", c.getId(), "name", c.getName()));
        }

        List<Map<String, Object>> dishList = new ArrayList<>();
        for (Dish d : dishes) {
            if (categoryId != null && !categoryId.equals(d.getCategoryId())) {
                continue;
            }
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", d.getId());
            m.put("name", d.getName());
            m.put("price", d.getPrice());
            m.put("stock", d.getStock());
            m.put("categoryId", d.getCategoryId());
            m.put("categoryName", catNames.getOrDefault(d.getCategoryId(), ""));
            m.put("isRecommend", d.getIsRecommend() != null && d.getIsRecommend() == 1);
            m.put("monthlySales", d.getMonthlySales());
            dishList.add(m);
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("merchantId", merchantId);
        result.put("merchantName", vo.get("shopName"));
        result.put("categories", catList);
        result.put("dishes", dishList);
        return result;
    }
}
