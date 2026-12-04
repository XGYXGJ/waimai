package com.waimai.ai.tool.service;

import com.waimai.ai.tool.entity.ToolCallLog;
import com.waimai.ai.tool.mapper.ToolCallLogMapper;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 工具调用日志异步落库服务。
 * <p>使用内部专用线程池而不是 Spring {@code @Async}：不向容器暴露 Executor Bean，
 * 避免影响宿主应用（waimai-server）自己的默认异步线程池。
 * 队列满时由调用线程自己写入（CallerRuns），以背压代替丢日志；写入失败只记录错误日志。
 */
@Slf4j
@Service
public class ToolCallLogService {

    private final ToolCallLogMapper logMapper;
    private final ThreadPoolExecutor executor;

    public ToolCallLogService(ToolCallLogMapper logMapper) {
        this.logMapper = logMapper;
        AtomicInteger seq = new AtomicInteger();
        this.executor = new ThreadPoolExecutor(
            2, 4, 60, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(1000),
            r -> {
                Thread t = new Thread(r, "tool-log-" + seq.incrementAndGet());
                t.setDaemon(true);
                return t;
            },
            new ThreadPoolExecutor.CallerRunsPolicy());
    }

    /**
     * 异步保存一条调用日志
     */
    public void saveAsync(ToolCallLog callLog) {
        executor.execute(() -> {
            try {
                logMapper.insert(callLog);
            } catch (Exception e) {
                log.error("⚠️  工具日志记录失败: tool={}", callLog.getToolName(), e);
            }
        });
    }

    @PreDestroy
    void shutdown() {
        executor.shutdown();
        try {
            if (!executor.awaitTermination(10, TimeUnit.SECONDS)) {
                executor.shutdownNow();
            }
        } catch (InterruptedException e) {
            executor.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }
}
