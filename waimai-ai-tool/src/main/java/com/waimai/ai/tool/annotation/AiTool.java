package com.waimai.ai.tool.annotation;

import java.lang.annotation.*;

/**
 * 标记一个方法为 AI 可调用工具。
 * AI 助手会根据此注解的元信息生成 Function Calling Schema。
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface AiTool {

    /**
     * 工具名称（唯一标识符），格式：{domain}_{action}
     * 例如：query_order, apply_refund, search_merchants
     */
    String name();

    /**
     * 工具描述（AI 用于理解何时调用此工具）
     * 应包含：功能说明 + 使用场景 + 参数说明
     */
    String description();

    /**
     * 所需角色（RBAC 权限），为空表示无需登录
     */
    String[] requiredRoles() default {};

    /**
     * 是否需要二次确认（高风险操作如退款、取消订单）
     */
    boolean requiresConfirmation() default false;

    /**
     * 返回的卡片类型（用于前端渲染）
     * 例如：order_detail, refund_form, merchant_list
     */
    String cardType() default "";

    /**
     * 参数声明（用于生成 Function Calling Schema 与执行前校验）。
     * 工具方法统一接收 ToolRequest，无法从方法签名反射参数，因此在此显式声明。
     */
    AiParam[] params() default {};
}
