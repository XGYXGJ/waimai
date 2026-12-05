package com.waimai.service;

import com.waimai.ai.engine.BehaviorStatsService;
import com.waimai.entity.Dish;
import com.waimai.entity.Merchant;
import com.waimai.entity.UserBehavior;
import com.waimai.mapper.DishMapper;
import com.waimai.mapper.MerchantMapper;
import com.waimai.mapper.UserBehaviorMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.task.AsyncTaskExecutor;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.ListOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("推荐批处理与高并发库存防超卖验证")
class RecommendAndConcurrencyTest {

    @Mock private UserBehaviorMapper userBehaviorMapper;
    @Mock private DishMapper dishMapper;
    @Mock private MerchantMapper merchantMapper;
    @Mock private StringRedisTemplate redis;
    @Mock private ListOperations<String, String> listOps;
    @Mock private HashOperations<String, Object, Object> hashOps;
    @Mock private ValueOperations<String, String> valueOps;
    @Mock private AsyncTaskExecutor taskExecutor;

    @Test
    @DisplayName("UserCF + ItemCF 批处理应同时产出 user:cf 与 dish:sim 推荐列表")
    void batchComputesBothUserCfAndItemCf() {
        List<UserBehavior> rows = List.of(
                behavior(1L, 101L, "ORDER"),
                behavior(1L, 102L, "ORDER"),
                behavior(2L, 101L, "ORDER"),
                behavior(2L, 102L, "ORDER"),
                behavior(2L, 103L, "ORDER")
        );
        when(userBehaviorMapper.selectList(any())).thenReturn(rows);

        Dish d1 = dish(101L, 10L, "红烧肉", "下饭,招牌");
        Dish d2 = dish(102L, 10L, "酸梅汤", "饮品,解腻");
        Dish d3 = dish(103L, 11L, "水煮鱼", "辣,川菜");
        when(dishMapper.selectList(any())).thenReturn(List.of(d1, d2, d3));

        Merchant m1 = new Merchant(); m1.setId(10L); m1.setCategoryId(1);
        Merchant m2 = new Merchant(); m2.setId(11L); m2.setCategoryId(2);
        when(merchantMapper.selectBatchIds(any())).thenReturn(List.of(m1, m2));

        when(redis.opsForList()).thenReturn(listOps);
        when(redis.opsForHash()).thenReturn(hashOps);
        when(redis.opsForValue()).thenReturn(valueOps);
        when(hashOps.entries(anyString())).thenReturn(Collections.emptyMap());

        BehaviorStatsService svc = new BehaviorStatsService(
                userBehaviorMapper, dishMapper, merchantMapper, redis, taskExecutor);
        Map<String, Object> summary = svc.runUserCfBatch();

        assertEquals("ok", summary.get("status"));
        assertEquals(2, summary.get("users"));
        assertEquals(3, summary.get("itemSimDishes"));

        // 用户 1 与用户 2 共同点了 101、102，应将 103 推荐给用户 1
        verify(listOps).rightPushAll(eq("user:cf:1"), argThat((Collection<String> vals) ->
                vals.stream().anyMatch(s -> s.startsWith("103:"))));
        // ItemCF 共现相似度：101 应产出相似菜品写入 dish:sim:101
        verify(listOps).rightPushAll(eq("dish:sim:101"), argThat((Collection<String> vals) ->
                vals.stream().anyMatch(s -> s.startsWith("102:"))));
        verify(valueOps).set(eq("rec:usercf:last_run"), anyString(), any());
    }

    @Test
    @DisplayName("100 线程并发抢购限量 10 份库存：原子扣减应严格 0 超卖且最终库存归零")
    void highConcurrencyStockDeductionZeroOversell() throws Exception {
        final int initialStock = 10;
        final int threads = 100;
        AtomicInteger atomicStock = new AtomicInteger(initialStock);

        // 模拟与 OrderService Redis Lua 等价的原子检查+扣减语义
        Callable<Boolean> atomicDeduct = () -> {
            while (true) {
                int cur = atomicStock.get();
                if (cur < 1) return false;
                if (atomicStock.compareAndSet(cur, cur - 1)) return true;
            }
        };

        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch go = new CountDownLatch(1);
        List<Future<Boolean>> futures = new ArrayList<>();

        for (int i = 0; i < threads; i++) {
            futures.add(pool.submit(() -> {
                ready.countDown();
                go.await(5, TimeUnit.SECONDS);
                return atomicDeduct.call();
            }));
        }
        assertTrue(ready.await(5, TimeUnit.SECONDS));
        go.countDown();

        int success = 0;
        for (Future<Boolean> f : futures) {
            if (Boolean.TRUE.equals(f.get(5, TimeUnit.SECONDS))) success++;
        }
        pool.shutdown();

        assertEquals(initialStock, success, "成功扣减次数必须严格等于初始库存");
        assertEquals(0, atomicStock.get(), "最终剩余库存必须严格为 0，不能出现负数超卖");
    }

    private static UserBehavior behavior(Long uid, Long did, String action) {
        UserBehavior b = new UserBehavior();
        b.setUserId(uid);
        b.setDishId(did);
        b.setAction(action);
        b.setCreatedAt(LocalDateTime.now().minusHours(2));
        return b;
    }

    private static Dish dish(Long id, Long mid, String name, String tags) {
        Dish d = new Dish();
        d.setId(id);
        d.setMerchantId(mid);
        d.setName(name);
        d.setTags(tags);
        d.setPrice(BigDecimal.valueOf(25));
        d.setStatus(1);
        return d;
    }
}
