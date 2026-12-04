package com.waimai.ai.tool.gateway;

import java.util.List;
import java.util.Map;

/**
 * 地址业务网关（SPI）
 * <p>由 waimai-server 提供实现并注入，工具模块只依赖本接口，避免反向依赖业务模块。
 */
public interface AddressGateway {

    /** 查询用户全部收货地址，元素字段：id/contact/phone/province/city/district/detail/tag/isDefault */
    List<Map<String, Object>> listByUser(Long userId);

    /**
     * 更新收货地址（addressId 必须属于 userId，越权由实现方校验）
     *
     * @param addressData 允许的 key：contact/phone/gender/province/city/district/detail/tag/isDefault
     * @return 更新后的地址 VO
     */
    Map<String, Object> update(Long userId, Long addressId, Map<String, Object> addressData);
}
