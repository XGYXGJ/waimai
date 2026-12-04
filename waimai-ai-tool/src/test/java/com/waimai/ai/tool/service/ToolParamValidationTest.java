package com.waimai.ai.tool.service;

import com.waimai.ai.tool.annotation.AiParam;
import com.waimai.ai.tool.annotation.AiTool;
import com.waimai.ai.tool.core.ToolRegistry;
import com.waimai.ai.tool.dto.ToolRequest;
import com.waimai.ai.tool.dto.ToolResponse;
import com.waimai.ai.tool.entity.ToolCallLog;
import com.waimai.ai.tool.mapper.ToolCallLogMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

/**
 * 参数 Schema 生成、必填/类型校验、异步日志落库测试
 */
@SpringBootTest
class ToolParamValidationTest {

    @Autowired
    private ToolExecutor toolExecutor;

    @Autowired
    private ToolRegistry toolRegistry;

    @MockBean
    private ToolCallLogMapper logMapper;

    private ToolRequest request(Map<String, Object> args) {
        ToolRequest r = new ToolRequest();
        r.setToolName("param_test_tool");
        r.setArgs(args);
        r.setUserId(1L);
        return r;
    }

    @Test
    @SuppressWarnings("unchecked")
    void openAiSchemaContainsPropertiesAndRequired() {
        Map<String, Object> fn = toolRegistry.getTool("param_test_tool").toOpenAIFunction();
        Map<String, Object> parameters = (Map<String, Object>) fn.get("parameters");
        Map<String, Object> props = (Map<String, Object>) parameters.get("properties");

        assertEquals(2, props.size());
        assertEquals("integer", ((Map<String, Object>) props.get("merchantId")).get("type"));
        assertEquals("string", ((Map<String, Object>) props.get("keyword")).get("type"));
        assertEquals(List.of("merchantId"), parameters.get("required"));
    }

    @Test
    void missingRequiredParamReturnsInvalidParams() {
        ToolResponse resp = toolExecutor.execute(request(new HashMap<>(Map.of("keyword", "x"))));
        assertFalse(resp.isSuccess());
        assertEquals("INVALID_PARAMS", resp.getErrorCode());
        assertTrue(resp.getMessage().contains("merchantId"));
    }

    @Test
    void nullArgsReturnsInvalidParamsInsteadOfNpe() {
        ToolResponse resp = toolExecutor.execute(request(null));
        assertEquals("INVALID_PARAMS", resp.getErrorCode());
    }

    @Test
    void blankStringCountsAsMissing() {
        ToolResponse resp = toolExecutor.execute(request(new HashMap<>(Map.of("merchantId", "  "))));
        assertEquals("INVALID_PARAMS", resp.getErrorCode());
    }

    @Test
    void wrongTypeReturnsInvalidParams() {
        ToolResponse resp = toolExecutor.execute(request(new HashMap<>(Map.of("merchantId", "abc"))));
        assertEquals("INVALID_PARAMS", resp.getErrorCode());
        assertTrue(resp.getMessage().contains("merchantId"));
    }

    @Test
    void numericStringIsAcceptedForInteger() {
        ToolResponse resp = toolExecutor.execute(request(new HashMap<>(Map.of("merchantId", "101"))));
        assertTrue(resp.isSuccess(), resp.getMessage());
    }

    @Test
    void validCallSucceedsAndLogIsWrittenAsynchronously() {
        ToolResponse resp = toolExecutor.execute(request(new HashMap<>(Map.of("merchantId", 101))));
        assertTrue(resp.isSuccess(), resp.getMessage());
        verify(logMapper, timeout(2000)).insert(any(ToolCallLog.class));
    }

    @Test
    void logFailureDoesNotAffectResponse() {
        org.mockito.Mockito.doThrow(new RuntimeException("db down"))
            .when(logMapper).insert(any(ToolCallLog.class));
        ToolResponse resp = toolExecutor.execute(request(new HashMap<>(Map.of("merchantId", 101))));
        assertTrue(resp.isSuccess(), resp.getMessage());
        verify(logMapper, timeout(2000)).insert(any(ToolCallLog.class));
    }

    @Component
    public static class ParamTestTool {

        @AiTool(
            name = "param_test_tool",
            description = "参数校验测试工具",
            params = {
                @AiParam(name = "merchantId", type = "integer", description = "商户 ID", required = true),
                @AiParam(name = "keyword", type = "string", description = "关键词")
            }
        )
        public ToolResponse execute(ToolRequest request) {
            return ToolResponse.success(Map.of("merchantId", request.getLong("merchantId")));
        }
    }
}
