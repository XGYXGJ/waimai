package com.waimai.gateway;

import com.waimai.ai.tool.gateway.PaymentGateway;
import com.waimai.service.PaymentService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * PaymentGateway 实现：对接 PaymentService
 */
@Component
@RequiredArgsConstructor
public class PaymentGatewayImpl implements PaymentGateway {

    private final PaymentService paymentService;

    @Override
    public Map<String, Object> byOrder(Long userId, Long orderId) {
        return paymentService.byOrder(userId, orderId);
    }

    @Override
    public Map<String, Object> byTradeNo(String tradeNo) {
        return paymentService.byTradeNo(tradeNo);
    }

    @Override
    public Map<String, Object> retry(Long userId, Long orderId) {
        // precreate 幂等复用 CREATED 支付单，天然支持"重新支付"
        return paymentService.precreate(userId, orderId);
    }
}
