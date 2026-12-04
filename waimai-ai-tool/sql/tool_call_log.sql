-- 工具调用日志表
-- 与主模块 sql/waimai_ai_tool.sql 保持一致，可任选其一执行

CREATE TABLE IF NOT EXISTS tool_call_log (
    id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '日志ID',
    tool_name VARCHAR(50) NOT NULL COMMENT '工具名称',
    user_id BIGINT COMMENT '调用用户ID',
    session_id VARCHAR(64) COMMENT '会话ID',
    args LONGTEXT COMMENT '调用参数（JSON）',
    result LONGTEXT COMMENT '返回结果（JSON）',
    success TINYINT(1) NOT NULL COMMENT '是否执行成功',
    error_message VARCHAR(500) COMMENT '错误信息',
    duration BIGINT COMMENT '执行耗时（毫秒）',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '调用时间',

    INDEX idx_tool_name (tool_name),
    INDEX idx_user_id (user_id),
    INDEX idx_created_at (created_at)
) COMMENT 'AI工具调用日志表' CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;

-- 查询最近 10 次工具调用
-- SELECT tool_name, user_id, success, duration, created_at
-- FROM tool_call_log ORDER BY created_at DESC LIMIT 10;

-- 工具调用成功率
-- SELECT tool_name, COUNT(*) AS total_calls,
--        ROUND(SUM(success = 1) * 100.0 / COUNT(*), 2) AS success_rate
-- FROM tool_call_log GROUP BY tool_name ORDER BY total_calls DESC;
