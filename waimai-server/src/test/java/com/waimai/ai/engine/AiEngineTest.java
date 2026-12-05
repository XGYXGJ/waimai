package com.waimai.ai.engine;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.waimai.ai.tool.core.ToolRegistry;
import com.waimai.ai.tool.dto.CardData;
import com.waimai.ai.tool.dto.ToolRequest;
import com.waimai.ai.tool.dto.ToolResponse;
import com.waimai.ai.tool.service.ToolExecutor;
import com.waimai.dto.WebDTO;
import com.waimai.entity.AiModel;
import com.waimai.entity.ChatSession;
import com.waimai.mapper.*;
import com.waimai.service.AiService;
import com.waimai.service.RecommendService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import com.sun.net.httpserver.HttpServer;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AiEngineTest {

    @Mock AiModelMapper aiModelMapper;
    @Mock LlmGateway llmGateway;
    @Mock BehaviorStatsService behaviorStatsService;
    @Mock OrdersMapper ordersMapper;
    @Mock RiderMapper riderMapper;
    @Mock MerchantMapper merchantMapper;
    @Mock ReviewMapper reviewMapper;
    @Mock DishSalesDailyMapper dishSalesDailyMapper;
    @Mock DishMapper dishMapper;
    @Mock ChatSessionMapper chatSessionMapper;
    @Mock ChatMessageMapper chatMessageMapper;
    @Mock StringRedisTemplate redis;
    @Mock ValueOperations<String, String> valueOps;
    @Mock RecommendService recommendService;
    @Mock ToolRegistry toolRegistry;
    @Mock ToolExecutor toolExecutor;

    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
    }

    @Test
    void modelRegistry_movesFailedModelToBackOfChain() {
        AiModel m1 = new AiModel();
        m1.setId(1L);
        m1.setName("DeepSeek");
        m1.setProvider("openai");
        m1.setBaseUrl("https://api.deepseek.com");
        m1.setApiKey("sk-test");
        m1.setModelId("deepseek-chat");
        m1.setEnabled(1);
        m1.setPriority(10);

        AiModel m2 = new AiModel();
        m2.setId(2L);
        m2.setName("Ollama");
        m2.setProvider("ollama");
        m2.setBaseUrl("http://127.0.0.1:11434");
        m2.setModelId("qwen2.5:7b");
        m2.setEnabled(1);
        m2.setPriority(20);

        when(aiModelMapper.selectList(any())).thenReturn(List.of(m1, m2));

        LlmModelRegistry registry = new LlmModelRegistry(aiModelMapper);
        assertEquals("deepseek-chat", registry.enabled().get(0).getModelId());

        // m1 失败一次后进入冷却期，降级链应把健康的 m2 排到前面
        registry.record(m1, false, "timeout");
        List<AiModel> afterFail = registry.enabled();
        assertEquals("qwen2.5:7b", afterFail.get(0).getModelId());
        assertEquals("deepseek-chat", afterFail.get(1).getModelId());

        // 清除缓存与冷却后恢复优先级
        registry.invalidate();
        assertEquals("deepseek-chat", registry.enabled().get(0).getModelId());
    }

    @Test
    void llmGateway_parseJson_handlesMarkdownFenceAndProse() {
        LlmModelRegistry registry = new LlmModelRegistry(aiModelMapper);
        LlmGateway gateway = new LlmGateway(registry, objectMapper);

        JsonNode arr = gateway.parseJson("```json\n[{\"dishId\":10,\"reason\":\"香辣过瘾\"}]\n```");
        assertTrue(arr.isArray());
        assertEquals(10L, arr.get(0).get("dishId").asLong());

        JsonNode obj = gateway.parseJson("分析结果如下：{\"sentiment\":\"POS\",\"score\":0.92} 感谢反馈");
        assertEquals("POS", obj.get("sentiment").asText());
        assertEquals(0.92, obj.get("score").asDouble(), 0.001);
    }

    @Test
    @SuppressWarnings("unchecked")
    void aiService_chat_executesInProcessToolLoopAndReturnsCardAndConfirmation() {
        when(redis.opsForValue()).thenReturn(valueOps);
        when(valueOps.increment(anyString())).thenReturn(1L);

        ChatSession session = new ChatSession();
        session.setId(100L);
        session.setUserId(7L);
        when(chatSessionMapper.selectList(any())).thenReturn(List.of(session));
        when(chatMessageMapper.selectList(any())).thenReturn(List.of());
        when(ordersMapper.selectList(any())).thenReturn(List.of());
        when(toolRegistry.toOpenAIFunctions()).thenReturn(List.of(
                Map.of("name", "query_order", "description", "查询订单", "parameters", Map.of("type", "object")),
                Map.of("name", "cancel_order", "description", "取消订单", "parameters", Map.of("type", "object"))
        ));

        // 第一轮：LLM 请求调用 query_order 和 cancel_order
        when(llmGateway.chatTurn(anyList(), any(), anyDouble(), anyInt()))
                .thenReturn(new LlmGateway.LlmTurn(
                        "",
                        List.of(
                                new LlmGateway.ToolCall("c1", "query_order", Map.of("orderId", 501), "{\"orderId\":501}"),
                                new LlmGateway.ToolCall("c2", "cancel_order", Map.of("orderId", 501), "{\"orderId\":501}")
                        ),
                        true))
                // 第二轮：LLM 收到工具结果后返回自然语言总结
                .thenReturn(new LlmGateway.LlmTurn("已查到您的订单，如需取消请点击下方确认按钮。", List.of(), true));

        CardData orderCard = CardData.builder().cardType("order_detail").title("订单 #501").build();
        when(toolExecutor.execute(argThat(r -> r != null && "query_order".equals(r.getToolName()))))
                .thenReturn(ToolResponse.success(Map.of("id", 501), orderCard));
        when(toolExecutor.execute(argThat(r -> r != null && "cancel_order".equals(r.getToolName()))))
                .thenReturn(ToolResponse.builder()
                        .success(false)
                        .errorCode("REQUIRES_CONFIRMATION")
                        .message("此操作需要用户确认")
                        .data(Map.of("confirmText", "确定要取消订单 501 吗？"))
                        .build());

        AiService aiService = new AiService(
                llmGateway, behaviorStatsService, ordersMapper, riderMapper, merchantMapper,
                reviewMapper, dishSalesDailyMapper, dishMapper, chatSessionMapper, chatMessageMapper,
                redis, recommendService, toolRegistry, toolExecutor, objectMapper);

        WebDTO.ChatSendReq req = new WebDTO.ChatSendReq();
        req.setContent("帮我查一下订单501并取消");
        Map<String, Object> result = aiService.chat(7L, req);

        assertEquals(false, result.get("degraded"));
        assertTrue(String.valueOf(result.get("reply")).contains("确认按钮"));
        List<CardData> cards = (List<CardData>) result.get("cards");
        assertEquals(1, cards.size());
        assertEquals("order_detail", cards.get(0).getCardType());

        List<Map<String, Object>> confirms = (List<Map<String, Object>>) result.get("pendingConfirmations");
        assertEquals(1, confirms.size());
        assertEquals("cancel_order", confirms.get(0).get("toolName"));
        assertEquals("确定要取消订单 501 吗？", confirms.get(0).get("confirmText"));

        verify(toolExecutor, times(2)).execute(argThat((ToolRequest r) -> r != null && Long.valueOf(7L).equals(r.getUserId())));
    }

    @Test
    void llmGateway_threeTierFallback_circuitBreaksPrimarySkipsInCooldownAndThrowsWhenAllFail() throws Exception {
        AtomicInteger primaryHits = new AtomicInteger();
        AtomicInteger backupHits = new AtomicInteger();
        AtomicInteger backupStatus = new AtomicInteger(200);

        HttpServer mockUpstream = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        mockUpstream.createContext("/primary/chat/completions", exchange -> {
            primaryHits.incrementAndGet();
            byte[] body = "{\"error\":{\"message\":\"Authentication Fails\"}}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(401, body.length);
            try (OutputStream os = exchange.getResponseBody()) { os.write(body); }
        });
        mockUpstream.createContext("/backup/chat/completions", exchange -> {
            backupHits.incrementAndGet();
            int st = backupStatus.get();
            byte[] body = (st == 200
                    ? "{\"choices\":[{\"message\":{\"content\":\"备用模型已接管\"}}]}"
                    : "{\"error\":{\"message\":\"Service Unavailable\"}}").getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(st, body.length);
            try (OutputStream os = exchange.getResponseBody()) { os.write(body); }
        });
        mockUpstream.start();
        try {
            int port = mockUpstream.getAddress().getPort();
            AiModel primary = new AiModel();
            primary.setId(1L);
            primary.setName("PrimaryInvalid");
            primary.setProvider("openai");
            primary.setBaseUrl("http://127.0.0.1:" + port + "/primary");
            primary.setApiKey("sk-invalid");
            primary.setModelId("primary-m1");
            primary.setEnabled(1);
            primary.setPriority(10);

            AiModel backup = new AiModel();
            backup.setId(2L);
            backup.setName("BackupHealthy");
            backup.setProvider("openai");
            backup.setBaseUrl("http://127.0.0.1:" + port + "/backup");
            backup.setApiKey("sk-valid");
            backup.setModelId("backup-m2");
            backup.setEnabled(1);
            backup.setPriority(20);

            when(aiModelMapper.selectList(any())).thenReturn(List.of(primary, backup));
            LlmModelRegistry registry = new LlmModelRegistry(aiModelMapper);
            LlmGateway gateway = new LlmGateway(registry, objectMapper);

            List<Map<String, Object>> msgs = List.of(Map.of("role", "user", "content", "你好"));

            // 1→2 级：主模型 401 熔断并自动切备用模型成功
            String reply1 = gateway.chat(msgs, false, 0.3, 64);
            assertEquals("备用模型已接管", reply1);
            assertEquals(1, primaryHits.get());
            assertEquals(1, backupHits.get());

            // 冷却期内第 2 次调用：直接跳过故障主模型，避免重复超时/报错开销
            String reply2 = gateway.chat(msgs, false, 0.3, 64);
            assertEquals("备用模型已接管", reply2);
            assertEquals(1, primaryHits.get(), "冷却期内不应再次优先尝试故障主模型");
            assertEquals(2, backupHits.get());

            // 3 级：备用模型也不可用时，整条降级链抛 LlmException 供上层业务做无阻塞兜底
            backupStatus.set(503);
            LlmGateway.LlmException ex = assertThrows(
                    LlmGateway.LlmException.class,
                    () -> gateway.chat(msgs, false, 0.3, 64));
            assertTrue(ex.getMessage().contains("降级链全部失败"));
        } finally {
            mockUpstream.stop(0);
        }
    }
}
