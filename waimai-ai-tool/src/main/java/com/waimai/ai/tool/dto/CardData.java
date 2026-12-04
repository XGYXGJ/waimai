package com.waimai.ai.tool.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

/**
 * 前端卡片数据 DTO
 * 用于在聊天界面中渲染富交互卡片（订单详情、退款表单等）
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CardData {

    /**
     * 卡片类型（决定前端使用哪个卡片组件渲染）
     * 例如：order_detail, refund_form, merchant_list, address_list 等
     */
    private String cardType;

    /**
     * 卡片标题
     */
    private String title;

    /**
     * 卡片副标题（可选）
     */
    private String subtitle;

    /**
     * 卡片数据（业务数据，前端根据 cardType 解析渲染）
     */
    private Map<String, Object> data;

    /**
     * 卡片操作按钮列表
     */
    private List<Action> actions;

    /**
     * 时间戳（毫秒）
     */
    private Long timestamp;

    /**
     * 卡片操作按钮
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class Action {

        /**
         * 按钮文字
         */
        private String label;

        /**
         * 跳转链接（内部路由或外部 URL）
         */
        private String url;

        /**
         * 调用另一个工具的名称
         */
        private String tool;

        /**
         * 工具参数
         */
        private Map<String, Object> args;

        /**
         * 按钮样式：primary | danger | default
         */
        private String style;

        /**
         * 二次确认文案（当需要用户确认时填写）
         */
        private String confirmText;
    }
}
