package com.waimai.gateway;

import com.waimai.ai.tool.gateway.AddressGateway;
import com.waimai.dto.WebDTO;
import com.waimai.entity.Address;
import com.waimai.mapper.AddressMapper;
import com.waimai.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * AddressGateway 实现：对接 UserService / AddressMapper
 */
@Component
@RequiredArgsConstructor
public class AddressGatewayImpl implements AddressGateway {

    private final UserService userService;
    private final AddressMapper addressMapper;

    @Override
    public List<Map<String, Object>> listByUser(Long userId) {
        @SuppressWarnings("unchecked")
        List<Address> records = (List<Address>) userService.addressList(userId).get("records");
        return records.stream().map(a -> {
            Map<String, Object> vo = new java.util.LinkedHashMap<>();
            vo.put("id", a.getId());
            vo.put("contact", a.getContact());
            vo.put("phone", a.getPhone());
            vo.put("province", a.getProvince());
            vo.put("city", a.getCity());
            vo.put("district", a.getDistrict());
            vo.put("detail", a.getDetail());
            vo.put("fullAddress", String.join("", a.getProvince() == null ? "" : a.getProvince(),
                    a.getCity() == null ? "" : a.getCity(),
                    a.getDistrict() == null ? "" : a.getDistrict(),
                    a.getDetail() == null ? "" : a.getDetail()));
            vo.put("tag", a.getTag());
            vo.put("isDefault", a.getIsDefault() != null && a.getIsDefault() == 1);
            return vo;
        }).map(m -> (Map<String, Object>) m).toList();
    }

    @Override
    public Map<String, Object> update(Long userId, Long addressId, Map<String, Object> addressData) {
        Address owned = addressMapper.selectById(addressId);
        if (owned == null || !owned.getUserId().equals(userId)) {
            throw new com.waimai.common.exception.BizException(
                    com.waimai.common.result.ResultCode.FORBIDDEN, "地址不存在或不属于当前用户");
        }
        WebDTO.AddressReq req = new WebDTO.AddressReq();
        req.setId(addressId);
        req.setContact(strOrDefault(addressData, "contact", owned.getContact()));
        req.setPhone(strOrDefault(addressData, "phone", owned.getPhone()));
        Object gender = addressData.get("gender");
        if (gender instanceof Number n) {
            req.setGender(n.intValue());
        } else {
            req.setGender(owned.getGender());
        }
        req.setProvince(strOrDefault(addressData, "province", owned.getProvince()));
        req.setCity(strOrDefault(addressData, "city", owned.getCity()));
        req.setDistrict(strOrDefault(addressData, "district", owned.getDistrict()));
        req.setDetail(strOrDefault(addressData, "detail", owned.getDetail()));
        // 保留既有经纬度与标签（仅当入参显式覆盖时更新），避免改门牌号把地图坐标冲掉
        Object lng = addressData.get("lng");
        Object lat = addressData.get("lat");
        req.setLng(lng instanceof Number n ? n.doubleValue() : (owned.getLng() == null ? null : owned.getLng().doubleValue()));
        req.setLat(lat instanceof Number n ? n.doubleValue() : (owned.getLat() == null ? null : owned.getLat().doubleValue()));
        req.setTag(strOrDefault(addressData, "tag", owned.getTag()));
        Object isDefault = addressData.get("isDefault");
        userService.addressSave(userId, req);
        if (Boolean.TRUE.equals(isDefault)) {
            // 复用 UserService#setDefault 保证该用户唯一默认地址
            userService.setDefault(userId, addressId);
        }
        Address updated = addressMapper.selectById(addressId);
        return Map.of("addressId", updated.getId(), "contact", updated.getContact(),
                "phone", updated.getPhone(), "detail", updated.getDetail());
    }

    private static String strOrDefault(Map<String, Object> data, String key, String fallback) {
        Object v = data.get(key);
        if (v == null) return fallback;
        String s = String.valueOf(v);
        return s.isBlank() ? fallback : s;
    }
}
