package com.waimai.ai.tool.gateway;

import java.util.Map;

/**
 * 商户业务网关（SPI）
 * <p>由 waimai-server 提供实现并注入。
 */
public interface MerchantGateway {

    /**
     * 搜索商户（已按配送范围过滤，含距离与动态配送费）
     *
     * @return {records: [{id, shopName, logo, rating, monthlySales, minOrderAmount,
     *         deliveryFee, distanceKm, deliveryRadiusKm, inRange, openStatus, ...}], total, pages}
     */
    Map<String, Object> search(Double lng, Double lat, String keyword, String sortType, int page, int size);

    /**
     * 商户详情，含 categories / dishes / coupons
     */
    Map<String, Object> detail(Long merchantId);

    /**
     * 菜单视图：{merchantName, categories: [{id, name}],
     * dishes: [{id, name, price, stock, categoryName, isRecommend, monthlySales}]}
     *
     * @param categoryId 可选，按分类过滤菜品
     */
    Map<String, Object> menu(Long merchantId, Long categoryId);
}
