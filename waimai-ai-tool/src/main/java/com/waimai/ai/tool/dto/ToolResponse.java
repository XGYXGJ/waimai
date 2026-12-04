package com.waimai.ai.tool.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 工具调用响应 DTO
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ToolResponse {

    /**
     * 执行是否成功
     */
    private boolean success;

    /**
     * 返回数据（可以是任意类型）
     */
    private Object data;

    /**
     * 前端卡片数据（用于渲染操作卡片）
     */
    private CardData card;

    /**
     * 返回消息（成功/错误提示）
     */
    private String message;

    /**
     * 错误代码
     */
    private String errorCode;

    /**
     * 创建成功响应（带卡片）
     */
    public static ToolResponse success(Object data, CardData card) {
        return ToolResponse.builder()
            .success(true)
            .data(data)
            .card(card)
            .message("操作成功")
            .build();
    }

    /**
     * 创建成功响应（不带卡片）
     */
    public static ToolResponse success(Object data) {
        return success(data, null);
    }

    /**
     * 创建成功响应（无数据）
     */
    public static ToolResponse success() {
        return success(null, null);
    }

    /**
     * 创建错误响应
     */
    public static ToolResponse error(String message, String errorCode) {
        return ToolResponse.builder()
            .success(false)
            .message(message)
            .errorCode(errorCode)
            .build();
    }

    /**
     * 创建错误响应（无错误代码）
     */
    public static ToolResponse error(String message) {
        return error(message, "TOOL_ERROR");
    }
}
