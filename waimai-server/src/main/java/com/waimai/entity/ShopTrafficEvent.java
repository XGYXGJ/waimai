package com.waimai.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("shop_traffic_event")
public class ShopTrafficEvent {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long merchantId;

    private Long userId;

    private String visitorKey;

    /** IMPRESSION / ENTER / CART_ADD / ORDER */
    private String eventType;

    /** HOME_HALL / STAR_HALL / SEARCH / SEARCH_AD / RECOMMEND / AI_CHAT / DIRECT */
    private String source;

    private Long dishId;

    private Long orderId;

    private BigDecimal amount;

    private LocalDateTime createdAt;
}
