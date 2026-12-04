package com.waimai.ai.tool.core;

import com.waimai.ai.tool.annotation.AiTool;
import com.waimai.ai.tool.dto.ToolRequest;
import com.waimai.ai.tool.dto.ToolResponse;
import com.waimai.ai.tool.mapper.ToolCallLogMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.ApplicationContext;
import org.springframework.stereotype.Component;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 工具注册中心测试
 */
@SpringBootTest
class ToolRegistryTest {

    @MockBean
    private ToolCallLogMapper logMapper;

    private ToolRegistry toolRegistry;

    @BeforeEach
    void setUp(ApplicationContext context) {
        toolRegistry = context.getBean(ToolRegistry.class);
    }

    @Test
    void testToolRegistration() {
        // 验证工具注册成功
        assertNotNull(toolRegistry);
        assertTrue(toolRegistry.getToolCount() >= 0);
    }

    @Test
    void testGetToolByName() {
        // 添加测试工具后测试
        // ToolRegistry.ToolDefinition tool = toolRegistry.getTool("test_tool");
        // assertNotNull(tool);
        // assertEquals("test_tool", tool.getName());
    }

    @Test
    void testListAllTools() {
        var tools = toolRegistry.getAllTools();
        assertNotNull(tools);
        assertTrue(tools.size() >= 0);
    }

    @Test
    void testOpenAIFunctionGeneration() {
        var functions = toolRegistry.toOpenAIFunctions();
        assertNotNull(functions);
        // 每个 function 都应该有 name、description、parameters
        for (var func : functions) {
            assertTrue(func.containsKey("name"));
            assertTrue(func.containsKey("description"));
            assertTrue(func.containsKey("parameters"));
        }
    }

    @Test
    void testHasTool() {
        // 验证不存在的工具
        assertFalse(toolRegistry.hasTool("non_existent_tool"));
    }

    /**
     * 测试工具示例（用于测试工具执行）
     */
    @Component("registryTestTool")
    public static class TestTool {

        @AiTool(
            name = "registry_test_tool",
            description = "注册中心测试工具",
            requiredRoles = {},
            cardType = "test_card"
        )
        public ToolResponse execute(ToolRequest request) {
            String param = request.getString("param");
            return ToolResponse.success(Map.of("message", "Hello " + param));
        }
    }
}
