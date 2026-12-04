package com.waimai.ai.tool.controller;

import com.waimai.ai.tool.core.ToolDefinition;
import com.waimai.ai.tool.core.ToolRegistry;
import com.waimai.ai.tool.dto.ToolRequest;
import com.waimai.ai.tool.dto.ToolResponse;
import com.waimai.ai.tool.service.ToolExecutor;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 工具调用 API 控制器
 * 提供工具执行、工具列表查询、OpenAI Function Schema 生成等接口
 */
@RestController
@RequestMapping("/api/ai-tools")
@RequiredArgsConstructor
public class ToolController {

    private final ToolExecutor toolExecutor;
    private final ToolRegistry toolRegistry;

    /**
     * 执行工具调用
     * POST /api/ai-tools/execute
     */
    @PostMapping("/execute")
    public ResponseEntity<ToolResponse> execute(@RequestBody ToolRequest request) {
        ToolResponse response = toolExecutor.execute(request);
        return ResponseEntity.ok(response);
    }

    /**
     * 获取所有可用工具列表
     * GET /api/ai-tools/list
     */
    @GetMapping("/list")
    public ResponseEntity<Map<String, Object>> listTools() {
        List<ToolDefinition> tools = toolRegistry.getAllTools();

        Map<String, Object> result = new HashMap<>();
        result.put("total", tools.size());
        result.put("tools", tools);

        return ResponseEntity.ok(result);
    }

    /**
     * 获取 OpenAI Function Calling Schema
     * GET /api/ai-tools/openai-functions
     * 返回格式符合 OpenAI API 的 Function Calling 规范
     */
    @GetMapping("/openai-functions")
    public ResponseEntity<List<Map<String, Object>>> openAIFunctions() {
        List<Map<String, Object>> functions = toolRegistry.toOpenAIFunctions();
        return ResponseEntity.ok(functions);
    }

    /**
     * 获取单个工具信息
     * GET /api/ai-tools/{toolName}
     */
    @GetMapping("/{toolName}")
    public ResponseEntity<?> getTool(@PathVariable String toolName) {
        ToolDefinition tool = toolRegistry.getTool(toolName);
        if (tool == null) {
            return ResponseEntity.notFound().build();
        }

        Map<String, Object> info = new HashMap<>();
        info.put("name", tool.getName());
        info.put("description", tool.getDescription());
        info.put("requiredRoles", tool.getRequiredRoles());
        info.put("requiresConfirmation", tool.isRequiresConfirmation());
        info.put("cardType", tool.getCardType());

        return ResponseEntity.ok(info);
    }

    /**
     * 获取工具统计信息
     * GET /api/ai-tools/stats
     */
    @GetMapping("/stats")
    public ResponseEntity<Map<String, Object>> stats() {
        Map<String, Object> stats = new HashMap<>();
        stats.put("totalTools", toolRegistry.getToolCount());
        stats.put("toolNames", toolRegistry.getToolNames());

        return ResponseEntity.ok(stats);
    }
}
