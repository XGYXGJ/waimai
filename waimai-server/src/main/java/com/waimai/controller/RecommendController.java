package com.waimai.controller;

import com.waimai.common.annotation.PublicApi;
import com.waimai.common.context.UserContext;
import com.waimai.common.result.R;
import com.waimai.service.AiService;
import com.waimai.service.RecommendService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/api/recommend")
@RequiredArgsConstructor
public class RecommendController {

    private final AiService aiService;
    private final RecommendService recommendService;

    /** 首页「AI 每日推荐」：6 个菜品 + AI 推荐理由 */
    @PublicApi
    @GetMapping("/daily")
    public R<Map<String, Object>> daily(@RequestParam(required = false) Double lng,
                                        @RequestParam(required = false) Double lat) {
        return R.ok(aiService.dailyRecommend(UserContext.userId(), lng, lat));
    }

    /** 冷启动：口味问卷画像初始化（注册后或首次进首页时调用） */
    @PostMapping("/preference")
    public R<Void> initPreference(@RequestBody Map<String, Object> body) {
        Long userId = UserContext.userId();
        if (userId == null) return R.fail(401, "请先登录");
        @SuppressWarnings("unchecked")
        List<String> tags = (List<String>) body.get("tags");
        aiService.initUserProfile(userId, tags);
        return R.ok(null);
    }

    /** 点击/下单反馈（前端埋点调用） */
    @PostMapping("/feedback")
    public R<Void> feedback(@RequestBody Map<String, Object> body) {
        Long userId = UserContext.userId();
        if (userId == null) return R.fail(401, "请先登录");
        Long logId = ((Number) body.get("logId")).longValue();
        String action = String.valueOf(body.getOrDefault("action", "click"));
        recommendService.feedback(userId, logId, action);
        return R.ok(null);
    }

    /** 推荐系统运行状态（管理端监控） */
    @com.waimai.common.annotation.RequireRole("ADMIN")
    @GetMapping("/stats")
    public R<Map<String, Object>> stats() {
        return R.ok(aiService.recommendStats());
    }
}
