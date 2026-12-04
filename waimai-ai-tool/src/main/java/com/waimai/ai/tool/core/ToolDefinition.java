package com.waimai.ai.tool.core;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.waimai.ai.tool.annotation.AiTool;
import com.waimai.ai.tool.dto.ToolRequest;
import com.waimai.ai.tool.dto.ToolResponse;
import lombok.Data;

import java.lang.reflect.Method;
import java.util.*;

/**
 * 工具定义（元信息 + 执行方法）
 */
@Data
public class ToolDefinition {

    /**
     * 工具名称（唯一标识符）
     */
    private String name;

    /**
     * 工具描述
     */
    private String description;

    /**
     * 所需角色
     */
    private String[] requiredRoles;

    /**
     * 是否需要二次确认
     */
    private boolean requiresConfirmation;

    /**
     * 卡片类型
     */
    private String cardType;

    /**
     * 参数定义（来自 @AiTool.params）
     */
    private List<ParamDefinition> params = new ArrayList<>();

    /**
     * 工具所属 Bean 对象（仅内部执行用，不序列化到 API）
     */
    @JsonIgnore
    private Object bean;

    /**
     * 执行方法（仅内部执行用，不序列化到 API）
     */
    @JsonIgnore
    private Method method;

    /**
     * 执行工具
     */
    public ToolResponse execute(ToolRequest request) throws Exception {
        try {
            return (ToolResponse) method.invoke(bean, request);
        } catch (java.lang.reflect.InvocationTargetException e) {
            // 解包真实异常，避免外层日志只看到 message=null 的 InvocationTargetException
            Throwable cause = e.getCause() != null ? e.getCause() : e;
            if (cause instanceof Exception) {
                throw (Exception) cause;
            }
            throw e;
        }
    }

    /**
     * 生成 OpenAI Function Calling Schema
     */
    public Map<String, Object> toOpenAIFunction() {
        Map<String, Object> function = new LinkedHashMap<>();
        function.put("name", name);
        function.put("description", description);

        Map<String, Object> properties = new LinkedHashMap<>();
        List<String> requiredNames = new ArrayList<>();
        for (ParamDefinition p : params) {
            Map<String, Object> prop = new LinkedHashMap<>();
            prop.put("type", p.getType());
            prop.put("description", p.getDescription());
            properties.put(p.getName(), prop);
            if (p.isRequired()) {
                requiredNames.add(p.getName());
            }
        }

        Map<String, Object> parameters = new LinkedHashMap<>();
        parameters.put("type", "object");
        parameters.put("properties", properties);
        parameters.put("required", requiredNames);

        function.put("parameters", parameters);
        return function;
    }

    /**
     * 校验调用参数：必填项是否缺失、已提供的值类型是否匹配。
     *
     * @return 错误描述列表，空列表表示通过
     */
    public List<String> validateArgs(Map<String, Object> args) {
        List<String> errors = new ArrayList<>();
        List<String> missing = new ArrayList<>();
        for (ParamDefinition p : params) {
            Object val = args == null ? null : args.get(p.getName());
            boolean absent = val == null || (val instanceof String s && s.isBlank());
            if (absent) {
                if (p.isRequired()) {
                    missing.add(p.getName());
                }
                continue;
            }
            if (!matchesType(p.getType(), val)) {
                errors.add("参数 [" + p.getName() + "] 类型应为 " + p.getType());
            }
        }
        if (!missing.isEmpty()) {
            errors.add(0, "缺少必填参数 " + missing);
        }
        return errors;
    }

    private static boolean matchesType(String type, Object val) {
        try {
            switch (type) {
                case "integer":
                    if (val instanceof Number n) {
                        return n.doubleValue() == Math.rint(n.doubleValue());
                    }
                    Long.parseLong(val.toString().trim());
                    return true;
                case "number":
                    if (val instanceof Number) {
                        return true;
                    }
                    Double.parseDouble(val.toString().trim());
                    return true;
                case "boolean":
                    return val instanceof Boolean
                        || "true".equalsIgnoreCase(val.toString())
                        || "false".equalsIgnoreCase(val.toString());
                case "object":
                    return val instanceof Map;
                default:
                    return !(val instanceof Map) && !(val instanceof Collection);
            }
        } catch (NumberFormatException e) {
            return false;
        }
    }

    /**
     * 是否需要用户权限
     */
    public boolean requiresAuthentication() {
        return requiredRoles != null && requiredRoles.length > 0;
    }
}
