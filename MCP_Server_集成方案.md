# MCP Server 集成方案
# 目标：让 Claude 调用本机 Deepseek 和 WorkBuddy

**生成日期**：2026-11-27  
**目的**：通过 MCP (Model Context Protocol) Server 让 Claude 能派发工作给本地工具

---

## 一、MCP 是什么？

**MCP (Model Context Protocol)** 是 Anthropic 推出的开放协议，允许：
- Claude 调用外部工具和服务
- 在 Claude Desktop 中加载自定义工具
- 类似于 ChatGPT 的 Plugin 机制，但是开源且协议标准

**优势**：
- 🟢 本地运行，不涉及数据隐私
- 🟢 与 Claude Desktop 集成，无需额外认证
- 🟢 支持自定义工具和数据源
- 🟢 可以离线使用

---

## 二、实施方案总览

```
┌─────────────────────────────────────┐
│   Claude Desktop                    │
│  (运行在 C:\Users\DOGorGOD\...)    │
└────────┬──────────────────────────┘
         │
         │ MCP 协议 (stdio/HTTP)
         ↓
┌─────────────────────────────────────┐
│   MCP Server (Python 或 Node.js)    │
│  - 工具 1: 调用 Deepseek API        │
│  - 工具 2: 调用 WorkBuddy           │
│  - 工具 3: 获取执行结果与验收       │
└────┬──────────────────────────┬────┘
     │                          │
     ↓                          ↓
┌───────────────┐      ┌──────────────┐
│ Deepseek      │      │ WorkBuddy    │
│ (桌面版)      │      │ (桌面版)     │
│ http://...    │      │ ???          │
└───────────────┘      └──────────────┘
```

---

## 三、实施前需要的信息

### 3.1 Deepseek 信息

**你需要查看的项目**：
1. 打开 Deepseek 桌面应用
2. 进入 **设置** → **开发者** 或 **API 设置**
3. 记录以下信息：

```yaml
deepseek:
  api_endpoint: "http://localhost:xxxx"  # API 服务地址
  port: xxxx                              # 端口号
  api_key: "sk-..."                       # 是否需要 API Key
  model: "deepseek-chat"                  # 模型名称
  auth_required: true/false               # 是否需要认证
  documentation_url: "..."                # API 文档地址（如有）
```

**具体步骤**：
- [ ] Deepseek 设置中是否有"本地 API"或"开发者模式"选项？
- [ ] API 端点是什么？
- [ ] 是否需要认证？如果需要，API Key 怎么获取？
- [ ] 支持哪些请求方式（REST、WebSocket）？

### 3.2 WorkBuddy 信息

**我需要了解**：
- WorkBuddy 是什么工具？（AI 助手、项目管理、任务分发等）
- 如何调用它？
  - 是否有 HTTP API？
  - 是否有本地 CLI？
  - 是否有 WebSocket 接口？
- 在你的系统中如何运行？（端口号、是否需要认证）

**请提供**：
```yaml
workbuddy:
  type: "..."                            # 工具类型
  launch_command: "..."                  # 如何启动
  api_endpoint: "http://localhost:xxxx"  # API 地址（如有）
  port: xxxx                              # 端口
  auth_required: true/false               # 是否需要认证
  api_key: "..."                          # API Key（如有）
  capabilities: []                        # 能提供的功能
```

---

## 四、MCP Server 实施步骤

### 步骤 1：确认必要信息

**清单**：
- [ ] Deepseek API 端点和认证方式
- [ ] WorkBuddy 调用方式和端点
- [ ] Python 3.8+ 或 Node.js 14+ 已安装
- [ ] Claude Desktop 已安装

### 步骤 2：创建 MCP Server

我将创建一个 Python MCP Server，包含：

```python
# mcp_server.py
from mcp.server import Server
from mcp.types import Tool, TextContent

server = Server("waimai-local-tools")

# 工具 1：调用 Deepseek
@server.tool()
def call_deepseek(prompt: str, model: str = "deepseek-chat") -> str:
    """
    调用本地 Deepseek 进行工作
    - prompt: 派发的工作描述
    - model: 使用的模型
    返回：Deepseek 的执行结果
    """
    # 实现调用 Deepseek API 的逻辑
    pass

# 工具 2：调用 WorkBuddy
@server.tool()
def dispatch_to_workbuddy(task: str, task_type: str = "general") -> str:
    """
    派发任务给 WorkBuddy
    - task: 任务描述
    - task_type: 任务类型
    返回：WorkBuddy 的处理结果
    """
    # 实现调用 WorkBuddy 的逻辑
    pass

# 工具 3：收集执行结果
@server.tool()
def get_execution_result(task_id: str) -> dict:
    """
    获取任务的执行结果与状态
    """
    pass
```

### 步骤 3：配置到 Claude Desktop

编辑 Claude Desktop 配置文件：
```
Windows: %APPDATA%\Claude\claude_desktop_config.json
macOS: ~/Library/Application Support/Claude/claude_desktop_config.json
Linux: ~/.config/Claude/claude_desktop_config.json
```

添加配置：
```json
{
  "mcpServers": {
    "waimai-local-tools": {
      "command": "python",
      "args": ["C:\\path\\to\\mcp_server.py"]
    }
  }
}
```

### 步骤 4：重启 Claude Desktop

关闭后重新打开 Claude Desktop，新工具就会出现。

---

## 五、工作流示例

### 场景 1：派发编码任务给 Deepseek

```
我：「帮我用 Deepseek 分析外卖系统的库存一致性问题」

Claude：
  → 调用 call_deepseek(prompt="分析库存一致性问题")
  → Deepseek 返回分析结果
  → 我总结并展示给你

工作流：
Claude → MCP Server → Deepseek API → 返回分析 → Claude 解读
```

### 场景 2：派发项目管理任务给 WorkBuddy

```
我：「创建一个库存优化的子任务清单」

Claude：
  → 调用 dispatch_to_workbuddy(task="创建子任务清单")
  → WorkBuddy 创建任务并返回 task_id
  → 我查询执行结果
  
工作流：
Claude → MCP Server → WorkBuddy → 创建任务 → 返回结果 → Claude 验收
```

---

## 六、下一步行动

### 🔵 立即需要

请提供以下信息：

1. **Deepseek API 配置**
   - API 端点（如 `http://localhost:8000`）
   - 是否需要 API Key
   - 是否需要特殊的请求头

2. **WorkBuddy 信息**
   - WorkBuddy 是什么？（工具名、功能）
   - 如何调用它？（API、CLI、其他）
   - 通信方式和地址

3. **环境确认**
   - 是否安装了 Python 3.8+？
   - Claude Desktop 版本号

### 🟡 然后我会

1. 创建 MCP Server 代码（Python）
2. 生成配置文件示例
3. 提供测试方案
4. 编写使用文档

### 🟢 最后你需要

1. 下载 MCP Server 代码
2. 修改配置中的端口/API Key
3. 编辑 Claude Desktop 配置文件
4. 重启 Claude Desktop
5. 测试新工具

---

## 七、附录：MCP 协议简介

**MCP 工具的三个部分**：

```python
# 1. 工具定义（告诉 Claude 有哪些工具）
tool_name = "call_deepseek"
description = "调用本地 Deepseek 进行工作"
input_schema = {
    "type": "object",
    "properties": {
        "prompt": {"type": "string", "description": "工作描述"},
        "model": {"type": "string", "description": "模型名"}
    },
    "required": ["prompt"]
}

# 2. 工具实现（实际执行的代码）
def call_deepseek(prompt: str, model: str) -> str:
    response = requests.post(
        "http://localhost:8000/chat/completions",
        json={"prompt": prompt, "model": model}
    )
    return response.json()["result"]

# 3. 工具注册（MCP Server 加载这个工具）
server.register_tool(tool_name, call_deepseek, input_schema)
```

**Claude 调用流程**：
```
Claude 看到工具定义 → 决定是否需要用这个工具
           ↓
  Claude 准备工具输入（prompt、model）
           ↓
  MCP Server 执行 call_deepseek(prompt, model)
           ↓
  返回结果给 Claude
           ↓
  Claude 继续对话，引用工具结果
```

---

## 总结

| 项 | 说明 |
|----|-----|
| **方案** | 创建 MCP Server，集成 Deepseek 和 WorkBuddy |
| **优势** | 本地运行、隐私安全、无需额外认证 |
| **需要的信息** | Deepseek API 配置 + WorkBuddy 调用方式 |
| **工作量** | 2-3 小时（包括测试） |
| **一次配置，长期使用** | ✅ 配置后可持续使用 |

---

**下一步**：请提供上述两个工具的详细信息，我立即开始实现 MCP Server！
