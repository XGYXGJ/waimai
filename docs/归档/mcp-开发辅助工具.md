# MCP 开发辅助工具（归档合并版）

> 原文：MCP_Server_实现代码.md / MCP_Server_集成方案.md / 部署指南_Deepseek_MCP.md（git 历史可查原文）
> **定位澄清：这是给 Claude Desktop 用的开发辅助工具，与外卖平台业务无关**，不要写进系统架构图。

## 是什么

`mcp_server.py`（stdio MCP Server）让 Claude Desktop 能代理调用 DeepSeek API，提供 5 个工具：
`call_deepseek`（通用文本）、`deepseek_code_review`（代码审查）、`deepseek_brainstorm`（头脑风暴）、`deepseek_explain`（概念解释）、`get_deepseek_stats`（JSONL 调用统计，日志在 `mcp_logs/`）。

## 现状（2026-11-30 安全整改后）

- API Key 不再硬编码，从环境变量 / 项目根 `.env` 读取（`os.environ.get("DEEPSEEK_API_KEY")`，脚本自带 `.env` 自动加载）
- 配套：`claude_desktop_config.json`（注册示例）、`deploy.sh` / `deploy.bat`（**注意：这两个是 MCP 注册脚本，不是项目部署脚本**）、`test_deepseek.py`（连通性自测）

## 用法

1. 在 `.env` 配好 `DEEPSEEK_API_KEY`
2. Claude Desktop 配置里注册 `mcp_server.py`（参考 `claude_desktop_config.json`）
3. 重启 Claude Desktop 即可使用上述 5 个工具
