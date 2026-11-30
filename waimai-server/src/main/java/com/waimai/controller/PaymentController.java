package com.waimai.controller;

import com.waimai.common.annotation.PublicApi;
import com.waimai.common.context.UserContext;
import com.waimai.common.result.R;
import com.waimai.service.PaymentService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 支付接口。
 * /pay/mock/notify 与 /pay/trade/** 为「网关视角」接口：
 * 真实网关回调不携带用户登录态，收银台页匿名可访问，故标记 @PublicApi。
 */
@RestController
@RequestMapping("/api/pay")
@RequiredArgsConstructor
public class PaymentController {

    private final PaymentService paymentService;

    /** 模拟网关异步通知（任何人访问收银台后触发，幂等） */
    @PublicApi
    @PostMapping("/mock/notify")
    public R<Void> mockNotify(@RequestBody Map<String, String> body) {
        String tradeNo = body == null ? null : body.get("tradeNo");
        if (tradeNo == null || tradeNo.isBlank()) {
            return R.fail(40016, "缺少 tradeNo");
        }
        paymentService.handleNotify(tradeNo);
        return R.ok();
    }

    /** 按流水号查支付凭证（收银台匿名场景） */
    @PublicApi
    @GetMapping("/trade/{tradeNo}")
    public R<Map<String, Object>> byTradeNo(@PathVariable String tradeNo) {
        return R.ok(paymentService.byTradeNo(tradeNo));
    }

    /** 按订单查支付凭证（用户支付页轮询，需登录） */
    @GetMapping("/order/{orderId}")
    public R<Map<String, Object>> byOrder(@PathVariable Long orderId) {
        return R.ok(paymentService.byOrder(UserContext.userId(), orderId));
    }
}
