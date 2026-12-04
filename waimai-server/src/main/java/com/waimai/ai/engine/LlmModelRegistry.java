package com.waimai.ai.engine;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.waimai.entity.AiModel;
import com.waimai.mapper.AiModelMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * AI 模型池注册表（Java 原生实现，替代原 Python registry.py）。
 *
 * <p>直接读取 MySQL {@code ai_model} 表（按 priority ASC, id ASC），内置 30s 内存缓存与
 * 失败冷却机制（首次冷却 60s，连续失败线性退避，上限 600s）。冷却中的模型会被排到降级链末尾，
 * 避免高优先级故障模型拖慢每一次请求。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class LlmModelRegistry {

    private static final long FAIL_COOLDOWN_MS = 60_000L;
    private static final long MAX_COOLDOWN_MS = 600_000L;
    private static final long CACHE_TTL_MS = 30_000L;

    private final AiModelMapper aiModelMapper;

    @Value("${waimai.ai.ollama-base-url:http://127.0.0.1:11434}")
    private String defaultOllamaBaseUrl;

    private volatile List<AiModel> cache = List.of();
    private volatile long cacheLoadedAt = 0L;
    private volatile String source = "init";
    private volatile String dbError = null;

    private final Map<String, ModelHealth> healthMap = new ConcurrentHashMap<>();
    private final Map<String, Long> cooldownUntil = new ConcurrentHashMap<>();
    private final Map<String, Integer> failCounts = new ConcurrentHashMap<>();
    private volatile Map<String, Object> currentActive = null;

    /** 返回全部已配置模型（30s 缓存，数据库无记录时回退内置默认） */
    public List<AiModel> all() {
        long now = System.currentTimeMillis();
        if (!cache.isEmpty() && (now - cacheLoadedAt) < CACHE_TTL_MS) {
            return cache;
        }
        synchronized (this) {
            now = System.currentTimeMillis();
            if (!cache.isEmpty() && (now - cacheLoadedAt) < CACHE_TTL_MS) {
                return cache;
            }
            try {
                List<AiModel> rows = aiModelMapper.selectList(
                        new QueryWrapper<AiModel>().orderByAsc("priority", "id"));
                dbError = null;
                if (rows != null && !rows.isEmpty()) {
                    source = "mysql";
                    cache = List.copyOf(rows);
                } else {
                    source = "default";
                    cache = defaultModels();
                }
            } catch (Exception e) {
                dbError = e.getClass().getSimpleName() + ": " + e.getMessage();
                log.warn("[AI] 读取 ai_model 表失败，使用内置默认模型池：{}", dbError);
                source = "default";
                cache = defaultModels();
            }
            cacheLoadedAt = System.currentTimeMillis();
            return cache;
        }
    }

    /** 按优先级升序给出可用候选模型（冷却中的排到末尾而非丢弃） */
    public List<AiModel> enabled() {
        long now = System.currentTimeMillis();
        List<AiModel> healthy = new ArrayList<>();
        List<AiModel> cooling = new ArrayList<>();
        for (AiModel m : all()) {
            if (!usable(m)) continue;
            long until = cooldownUntil.getOrDefault(modelKey(m), 0L);
            if (until > now) {
                cooling.add(m);
            } else {
                healthy.add(m);
            }
        }
        healthy.addAll(cooling);
        return healthy;
    }

    public boolean usable(AiModel m) {
        if (m == null || m.getEnabled() == null || m.getEnabled() != 1) return false;
        if (m.getModelId() == null || m.getModelId().isBlank()) return false;
        String provider = normalizeProvider(m.getProvider());
        if ("openai".equals(provider) && (m.getApiKey() == null || m.getApiKey().isBlank())) {
            return false;
        }
        return true;
    }

    /** 管理端改动模型配置后立刻清缓存与冷却状态 */
    public void invalidate() {
        synchronized (this) {
            cache = List.of();
            cacheLoadedAt = 0L;
            cooldownUntil.clear();
            failCounts.clear();
            healthMap.clear();
            currentActive = null;
        }
    }

    /** 记录一次模型调用成功或失败，驱动冷却调度与管理端观测 */
    public void record(AiModel m, boolean ok, String error) {
        String key = modelKey(m);
        long now = System.currentTimeMillis();
        String provider = normalizeProvider(m.getProvider());
        String err = error == null ? "" : (error.length() > 200 ? error.substring(0, 200) : error);

        healthMap.put(key, new ModelHealth(m.getName(), provider, m.getModelId(), ok, err, now / 1000.0));
        if (ok) {
            failCounts.remove(key);
            cooldownUntil.remove(key);
            Map<String, Object> cur = new LinkedHashMap<>();
            cur.put("name", m.getName());
            cur.put("provider", provider);
            cur.put("modelId", m.getModelId());
            cur.put("ts", now / 1000.0);
            currentActive = cur;
        } else {
            int fails = failCounts.merge(key, 1, Integer::sum);
            long penalty = Math.min(FAIL_COOLDOWN_MS * fails, MAX_COOLDOWN_MS);
            cooldownUntil.put(key, now + penalty);
        }
    }

    /** 管理端「模型池状态」展示结构（与前端 AiModels.vue 完全兼容） */
    public Map<String, Object> status() {
        all(); // 触发一次加载，避免刚启动时 source 为 init
        long now = System.currentTimeMillis();
        List<Map<String, Object>> models = new ArrayList<>();
        for (Map.Entry<String, ModelHealth> e : healthMap.entrySet()) {
            String key = e.getKey();
            ModelHealth h = e.getValue();
            long leftMs = Math.max(0L, cooldownUntil.getOrDefault(key, 0L) - now);
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("key", key);
            item.put("name", h.name());
            item.put("provider", h.provider());
            item.put("modelId", h.modelId());
            item.put("ok", h.ok());
            item.put("error", h.error());
            item.put("cooldownSec", (int) (leftMs / 1000L));
            item.put("fails", failCounts.getOrDefault(key, 0));
            models.add(item);
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("ok", true);
        out.put("reachable", true);
        out.put("source", source);
        out.put("mysqlError", dbError);
        out.put("current", currentActive);
        out.put("models", models);
        return out;
    }

    public static String modelKey(AiModel m) {
        return normalizeProvider(m.getProvider()) + ":" + (m.getModelId() == null ? "" : m.getModelId());
    }

    public static String normalizeProvider(String provider) {
        return provider == null || provider.isBlank() ? "openai" : provider.trim().toLowerCase(Locale.ROOT);
    }

    public String defaultOllamaBaseUrl() {
        return defaultOllamaBaseUrl;
    }

    private List<AiModel> defaultModels() {
        AiModel zen = new AiModel();
        zen.setId(0L);
        zen.setName("OpenCode Zen 免费模型");
        zen.setProvider("zen");
        zen.setModelId("mimo-v2.6-flash-free");
        zen.setEnabled(1);
        zen.setPriority(10);
        zen.setTimeout(60);
        zen.setRemark("内置默认（免密钥）");

        AiModel ollama = new AiModel();
        ollama.setId(0L);
        ollama.setName("本地 Ollama");
        ollama.setProvider("ollama");
        ollama.setBaseUrl(defaultOllamaBaseUrl);
        ollama.setModelId("qwen2.5:7b-instruct");
        ollama.setEnabled(1);
        ollama.setPriority(40);
        ollama.setTimeout(60);
        ollama.setRemark("内置默认（本地兜底）");

        return List.of(zen, ollama);
    }

    private record ModelHealth(String name, String provider, String modelId, boolean ok, String error, double ts) {}
}
