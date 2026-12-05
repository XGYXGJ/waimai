package com.waimai.controller;

import com.waimai.ai.tool.dto.ToolResponse;
import com.waimai.common.context.UserContext;
import com.waimai.common.result.R;
import com.waimai.dto.WebDTO;
import com.waimai.service.AiService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/ai")
@RequiredArgsConstructor
public class AiController {

    private final AiService aiService;

    /** AI 智能客服（支持 Function Calling 业务工具与动态卡片返回） */
    @PostMapping("/chat")
    public R<Map<String, Object>> chat(@RequestBody WebDTO.ChatSendReq req) {
        return R.ok(aiService.chat(UserContext.userId(), req));
    }

    /** 获取当前用户的 AI 客服历史聊天记录 */
    @GetMapping("/history")
    public R<java.util.List<Map<String, Object>>> history(@RequestParam(defaultValue = "60") int limit) {
        return R.ok(aiService.chatHistory(UserContext.userId(), limit));
    }

    /** 清空当前用户的 AI 客服历史聊天记录 */
    @DeleteMapping("/history")
    public R<Void> clearHistory() {
        aiService.clearChatHistory(UserContext.userId());
        return R.ok();
    }

    /** AI 卡片按钮 / 高风险操作二次确认执行入口（JWT 鉴权，userId 由服务端注入） */
    @PostMapping("/tool/execute")
    public R<ToolResponse> executeTool(@RequestBody WebDTO.AiToolExecuteReq req) {
        return R.ok(aiService.executeToolForUser(UserContext.userId(), req));
    }
}
