package com.waimai.ai.tool.core;

import com.waimai.ai.tool.annotation.AiTool;
import lombok.extern.slf4j.Slf4j;
import org.springframework.aop.support.AopUtils;
import org.springframework.context.ApplicationContext;
import org.springframework.context.event.ContextRefreshedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.lang.reflect.Method;
import java.util.*;

/**
 * 工具注册中心
 * <p>扫描所有 @AiTool 注解的方法并生成 Function Calling Schema。
 * 扫描在 ContextRefreshedEvent（全部单例就绪后）触发，避免 Bean 创建期的循环依赖。
 */
@Slf4j
@Component
public class ToolRegistry {

    private final Map<String, ToolDefinition> tools = new LinkedHashMap<>();
    private volatile boolean scanned = false;

    /**
     * 容器刷新完成后执行一次扫描（父子容器场景下可能多次触发，需幂等）
     */
    @EventListener(ContextRefreshedEvent.class)
    public void onContextRefreshed(ContextRefreshedEvent event) {
        if (scanned) {
            return;
        }
        synchronized (this) {
            if (scanned) {
                return;
            }
            scanAndRegisterTools(event.getApplicationContext());
            scanned = true;
        }
    }

    /**
     * 扫描所有带 @AiTool 注解的方法并注册
     */
    private void scanAndRegisterTools(ApplicationContext applicationContext) {
        Map<String, Object> beans = applicationContext.getBeansWithAnnotation(Component.class);

        for (Object bean : beans.values()) {
            Class<?> clazz = AopUtils.getTargetClass(bean);
            for (Method method : clazz.getDeclaredMethods()) {
                if (method.isAnnotationPresent(AiTool.class)) {
                    AiTool annotation = method.getAnnotation(AiTool.class);

                    ToolDefinition definition = new ToolDefinition();
                    definition.setName(annotation.name());
                    definition.setDescription(annotation.description());
                    definition.setRequiredRoles(annotation.requiredRoles());
                    definition.setRequiresConfirmation(annotation.requiresConfirmation());
                    definition.setCardType(annotation.cardType());
                    definition.setParams(Arrays.stream(annotation.params())
                        .map(p -> new ParamDefinition(p.name(), p.type(), p.description(), p.required()))
                        .toList());
                    definition.setBean(bean);
                    definition.setMethod(method);

                    tools.put(annotation.name(), definition);
                    log.info("✅ 注册 AI 工具: {} - {}", annotation.name(), annotation.description());
                }
            }
        }

        log.info("🎯 共注册 {} 个 AI 工具", tools.size());
    }

    /**
     * 获取工具定义
     */
    public ToolDefinition getTool(String name) {
        return tools.get(name);
    }

    /**
     * 获取所有工具
     */
    public List<ToolDefinition> getAllTools() {
        return new ArrayList<>(tools.values());
    }

    /**
     * 获取所有工具的名称
     */
    public Set<String> getToolNames() {
        return tools.keySet();
    }

    /**
     * 生成 OpenAI Function Calling Schema
     */
    public List<Map<String, Object>> toOpenAIFunctions() {
        List<Map<String, Object>> functions = new ArrayList<>();
        for (ToolDefinition tool : tools.values()) {
            functions.add(tool.toOpenAIFunction());
        }
        return functions;
    }

    /**
     * 检查工具是否存在
     */
    public boolean hasTool(String name) {
        return tools.containsKey(name);
    }

    /**
     * 获取工具总数
     */
    public int getToolCount() {
        return tools.size();
    }
}
