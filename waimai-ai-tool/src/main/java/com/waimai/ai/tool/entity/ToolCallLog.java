package com.waimai.ai.tool.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 工具调用日志表
 * 记录所有 AI 工具的调用日志，用于审计和性能分析
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@TableName("tool_call_log")
public class ToolCallLog {

    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 工具名称
     */
    private String toolName;

    /**
     * 调用用户 ID
     */
    private Long userId;

    /**
     * 会话 ID
     */
    private String sessionId;

    /**
     * 调用参数（JSON 格式）
     */
    private String args;

    /**
     * 返回结果（JSON 格式）
     */
    private String result;

    /**
     * 是否执行成功
     */
    private Boolean success;

    /**
     * 错误信息
     */
    private String errorMessage;

    /**
     * 执行耗时（毫秒）
     */
    private Long duration;

    /**
     * 调用时间
     */
    private LocalDateTime createdAt;
}
