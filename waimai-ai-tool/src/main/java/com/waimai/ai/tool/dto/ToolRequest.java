package com.waimai.ai.tool.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

/**
 * 工具调用请求 DTO
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ToolRequest {

    /**
     * 工具名称（唯一标识符）
     */
    private String toolName;

    /**
     * 工具参数（使用 Map 便于动态参数）
     */
    private Map<String, Object> args;

    /**
     * 调用用户 ID（从 JWT Token 中提取）
     */
    private Long userId;

    /**
     * 调用用户角色（可选，传入时参与 requiredRoles 校验）
     */
    private String userRole;

    /**
     * 会话 ID（用于追踪链路）
     */
    private String sessionId;

    /**
     * 是否已用户确认（用于二次确认的操作）
     */
    private Boolean confirmed;

    /**
     * 空安全地读取参数（args 为 null 时视为无参数）
     */
    private Object arg(String key) {
        return args == null ? null : args.get(key);
    }

    /**
     * 获取 Long 类型参数
     */
    public Long getLong(String key) {
        Object val = arg(key);
        if (val == null) return null;
        if (val instanceof Number) {
            return ((Number) val).longValue();
        }
        return Long.parseLong(val.toString().trim());
    }

    /**
     * 获取 String 类型参数
     */
    public String getString(String key) {
        Object val = arg(key);
        return val == null ? null : val.toString();
    }

    /**
     * 获取 Integer 类型参数
     */
    public Integer getInt(String key) {
        Object val = arg(key);
        if (val == null) return null;
        if (val instanceof Number) {
            return ((Number) val).intValue();
        }
        return Integer.parseInt(val.toString().trim());
    }

    /**
     * 获取 Double 类型参数
     */
    public Double getDouble(String key) {
        Object val = arg(key);
        if (val == null) return null;
        if (val instanceof Number) {
            return ((Number) val).doubleValue();
        }
        return Double.parseDouble(val.toString().trim());
    }

    /**
     * 获取 Boolean 类型参数
     */
    public Boolean getBoolean(String key) {
        Object val = arg(key);
        if (val == null) return null;
        if (val instanceof Boolean) {
            return (Boolean) val;
        }
        return Boolean.parseBoolean(val.toString());
    }
}
