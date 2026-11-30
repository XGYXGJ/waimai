package com.waimai.entity;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

/**
 * 支付单：支付凭证与退款记录的落库处。
 * 状态机: CREATED → SUCCESS → REFUNDED；CREATED → CLOSED（订单超时取消等）
 * 幂等键: trade_no 唯一索引，网关回调重复投递不会造成重复入账。
 */
@Data
@TableName("payment")
public class Payment {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    private Long orderId;

    private String orderNo;

    private Long userId;

    /** 创建支付单时从 orders.pay_amount 快照，退款按原额全额退 */
    private BigDecimal amount;

    /** 支付渠道：MOCK / ALIPAY / WXPAY */
    private String channel;

    /** CREATED / SUCCESS / CLOSED / REFUNDED */
    private String status;

    /** 支付流水号（唯一，幂等键） */
    private String tradeNo;

    private LocalDateTime payTime;

    private String refundNo;

    private BigDecimal refundAmount;

    private LocalDateTime refundTime;

    /** Mock 失败开关触发时的原因 */
    private String failReason;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
