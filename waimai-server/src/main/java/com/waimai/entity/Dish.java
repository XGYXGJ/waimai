package com.waimai.entity;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("dish")
public class Dish {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long merchantId;

    private Long categoryId;

    private String name;

    private String description;

    private String image;

    private BigDecimal price;

    private BigDecimal originalPrice;

    private String unit;

    private Integer stock;

    private Integer monthlySales;

    private BigDecimal rating;

    private String tags;

    /** 主要用料（如：精选清远黑棕鹅、丝苗米、秘制酸梅酱） */
    private String ingredients;

    /** 份量规格（如：约 480g / 1 人份） */
    private String portion;

    /** 口味与辣度（如：咸香微甜 · 不辣） */
    private String flavor;

    /** 商家注释 / 温馨提示 */
    private String merchantNote;

    /** 详情实拍多图 JSON 数组 */
    private String detailImages;

    /** 套餐内容明细 JSON 数组（每项含 group/name/qty/desc） */
    private String comboItems;

    /** 可选多规格配置 JSON 数组（每项含 name + options[{label, delta}]） */
    private String specsJson;

    private Integer isRecommend;

    private Integer status;

    private LocalDateTime createdAt;
}