package com.waimai.ai.tool.service;

import com.waimai.ai.tool.core.ToolDefinition;
import com.waimai.ai.tool.core.ToolRegistry;
import com.waimai.ai.tool.dto.ToolRequest;
import com.waimai.ai.tool.dto.ToolResponse;
import com.waimai.ai.tool.entity.ToolCallLog;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;

/**
 * 工具执行引擎
 * 负责权限校验、参数验证、工具执行、日志记录
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ToolExecutor {

    private final ToolRegistry toolRegistry;
    private final ToolCallLogService callLogService;

    /**
     * 执行工具调用
     */
    public ToolResponse execute(ToolRequest request) {
        long startTime = System.currentTimeMillis();
        ToolCallLog callLog = new ToolCallLog();
        callLog.setToolName(request.getToolName());
        callLog.setUserId(request.getUserId());
        callLog.setSessionId(request.getSessionId());
        callLog.setArgs(request.getArgs() != null ? request.getArgs().toString() : null);
        callLog.setCreatedAt(LocalDateTime.now());

        try {
            // 1. 获取工具定义
            ToolDefinition tool = toolRegistry.getTool(request.getToolName());
            if (tool == null) {
                log.warn("❌ 工具不存在: {}", request.getToolName());
                return ToolResponse.error("工具不存在: " + request.getToolName(), "TOOL_NOT_FOUND");
            }

            // 2. 权限校验
            validatePermission(tool, request.getUserId());

            // 3. 参数校验（必填/类型），失败时返回 INVALID_PARAMS，便于 LLM 补全参数后重试
            List<String> paramErrors = tool.validateArgs(request.getArgs());
            if (!paramErrors.isEmpty()) {
                String msg = "参数校验失败: " + String.join("; ", paramErrors);
                log.warn("❌ {}: tool={}", msg, request.getToolName());
                callLog.setSuccess(false);
                callLog.setErrorMessage(msg);
                callLog.setDuration(System.currentTimeMillis() - startTime);
                return ToolResponse.error(msg, "INVALID_PARAMS");
            }

            // 4. 二次确认（高风险操作）
            if (tool.isRequiresConfirmation() && !Boolean.TRUE.equals(request.getConfirmed())) {
                log.info("ℹ️  工具需要二次确认: {}", request.getToolName());
                return ToolResponse.builder()
                    .success(false)
                    .message("此操作需要用户确认")
                    .errorCode("REQUIRES_CONFIRMATION")
                    .build();
            }

            // 5. 执行工具
            log.info("🚀 执行工具: {} (userId: {})", request.getToolName(), request.getUserId());
            ToolResponse response = tool.execute(request);

            // 6. 记录日志
            callLog.setSuccess(response.isSuccess());
            callLog.setResult(response.getData() != null ? response.getData().toString() : null);
            callLog.setDuration(System.currentTimeMillis() - startTime);

            if (response.isSuccess()) {
                log.info("✅ 工具执行成功: {} (耗时: {}ms)",
                    request.getToolName(), callLog.getDuration());
            }

            return response;

        } catch (Exception e) {
            log.error("❌ 工具执行失败: tool={}, error={}",
                request.getToolName(), e.getMessage(), e);

            callLog.setSuccess(false);
            callLog.setErrorMessage(e.getMessage());
            callLog.setDuration(System.currentTimeMillis() - startTime);

            return ToolResponse.error(e.getMessage(), "TOOL_EXECUTION_ERROR");

        } finally {
            // 异步落库，不阻塞工具响应
            callLogService.saveAsync(callLog);
        }
    }

    /**
     * 权限校验
     */
    private void validatePermission(ToolDefinition tool, Long userId) {
        String[] requiredRoles = tool.getRequiredRoles();

        // 公开工具，无需校验
        if (requiredRoles.length == 0) {
            return;
        }

        // 需要登录
        if (userId == null) {
            throw new IllegalArgumentException("此操作需要登录");
        }

        // 注意：这里需要调用实际的权限校验方法
        // 由于 waimai-ai-tool 是独立模块，不依赖具体的用户服务，
        // 所以这里只做基础校验，具体权限校验由上层调用方负责
        log.debug("✓ 权限校验通过: userId={}, requiredRoles={}",
            userId, Arrays.toString(requiredRoles));
    }
}
