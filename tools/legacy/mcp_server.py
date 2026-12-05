#!/usr/bin/env python3
"""
MCP Server for Deepseek Integration
Allows Claude to call Deepseek API directly
"""

import httpx
import json
import os
import sys
from datetime import datetime
from pathlib import Path

# MCP 库导入（需要 pip install mcp）
try:
    from mcp.server import Server
    from mcp.server.stdio import stdio_server
except ImportError:
    print("Error: mcp library not found. Run: pip install mcp")
    sys.exit(1)

# ============ Deepseek 配置 ============
# API Key 从环境变量或项目根目录 .env 读取，不要硬编码到代码中
def _load_env(env_path: Path) -> None:
    if env_path.exists():
        for line in env_path.read_text(encoding="utf-8").splitlines():
            line = line.strip()
            if line and not line.startswith("#") and "=" in line:
                k, _, v = line.partition("=")
                os.environ.setdefault(k.strip(), v.strip().strip('"').strip("'"))


_load_env(Path(__file__).resolve().parent / ".env")

DEEPSEEK_API_KEY = os.environ.get("DEEPSEEK_API_KEY", "")
DEEPSEEK_BASE_URL = os.environ.get("DEEPSEEK_BASE_URL", "https://api.deepseek.com")
DEEPSEEK_MODEL = "deepseek-flash"

# ============ 本地日志目录 ============
LOG_DIR = Path(__file__).parent / "mcp_logs"
LOG_DIR.mkdir(exist_ok=True)

# ============ MCP Server 初始化 ============
server = Server("deepseek-mcp")


def log_call(prompt: str, result: str, task_type: str, tokens_used: int = 0):
    """记录 Deepseek 调用日志"""
    log_file = LOG_DIR / "deepseek_calls.jsonl"
    log_entry = {
        "timestamp": datetime.now().isoformat(),
        "task_type": task_type,
        "prompt_length": len(prompt),
        "result_length": len(result),
        "tokens_used": tokens_used
    }

    with open(log_file, "a", encoding="utf-8") as f:
        f.write(json.dumps(log_entry, ensure_ascii=False) + "\n")


@server.call_tool()
def call_deepseek(arguments: dict) -> list:
    """
    调用 Deepseek API 进行工作

    Args:
        prompt (str): 任务描述或问题
        task_type (str): 任务类型 (analysis/code-review/planning/documentation/brainstorm)
        temperature (float): 温度参数 (0.0-1.0)，默认 0.7
        max_tokens (int): 最大生成 token 数，默认 2000

    Returns:
        Deepseek 的执行结果
    """
    prompt = arguments.get("prompt", "")
    task_type = arguments.get("task_type", "general")
    temperature = float(arguments.get("temperature", 0.7))
    max_tokens = int(arguments.get("max_tokens", 2000))

    if not prompt:
        return [{
            "type": "text",
            "text": "❌ 错误：prompt 不能为空"
        }]

    try:
        # 调用 Deepseek API
        client = httpx.Client(timeout=60)
        response = client.post(
            f"{DEEPSEEK_BASE_URL}/chat/completions",
            headers={"Authorization": f"Bearer {DEEPSEEK_API_KEY}"},
            json={
                "model": DEEPSEEK_MODEL,
                "messages": [{"role": "user", "content": prompt}],
                "temperature": temperature,
                "max_tokens": max_tokens,
                "stream": False
            }
        )

        if response.status_code != 200:
            error_msg = f"❌ Deepseek API 错误: {response.status_code}"
            if response.text:
                try:
                    error_detail = response.json()
                    error_msg += f"\n{json.dumps(error_detail, ensure_ascii=False)}"
                except:
                    error_msg += f"\n{response.text}"
            return [{"type": "text", "text": error_msg}]

        data = response.json()
        result = data["choices"][0]["message"]["content"]
        tokens_used = data.get("usage", {}).get("total_tokens", 0)

        # 记录日志
        log_call(prompt, result, task_type, tokens_used)

        # 格式化输出
        output = f"""✅ Deepseek 执行完成

【模型】deepseek-flash
【任务类型】{task_type}
【Temperature】{temperature}
【Token 使用】{tokens_used}

【输入】
{prompt}

【输出】
{result}"""

        return [{"type": "text", "text": output}]

    except httpx.ConnectError:
        return [{
            "type": "text",
            "text": "❌ 连接失败：无法连接到 Deepseek API，请检查网络连接"
        }]
    except httpx.TimeoutException:
        return [{
            "type": "text",
            "text": "❌ 超时：Deepseek API 响应超时（60秒），请重试"
        }]
    except Exception as e:
        return [{
            "type": "text",
            "text": f"❌ 调用失败：{str(e)}"
        }]


@server.call_tool()
def deepseek_code_review(arguments: dict) -> list:
    """
    用 Deepseek 进行代码审查

    Args:
        code (str): 要审查的代码
        language (str): 编程语言 (python/java/javascript/etc)
        focus_areas (str): 重点关注的方面 (performance/security/style/etc)

    Returns:
        代码审查意见
    """
    code = arguments.get("code", "")
    language = arguments.get("language", "python")
    focus_areas = arguments.get("focus_areas", "general")

    if not code:
        return [{"type": "text", "text": "❌ 错误：code 不能为空"}]

    prompt = f"""请对以下 {language} 代码进行审查。

重点关注：{focus_areas}

代码：
```{language}
{code}
```

请提供：
1. 潜在的问题和 bug
2. 性能优化建议
3. 代码风格改进
4. 安全性建议
5. 总体评分（1-10）"""

    return call_deepseek({
        "prompt": prompt,
        "task_type": "code-review",
        "temperature": 0.5,
        "max_tokens": 3000
    })


@server.call_tool()
def deepseek_brainstorm(arguments: dict) -> list:
    """
    用 Deepseek 进行头脑风暴

    Args:
        topic (str): 话题
        num_ideas (int): 想要的想法数量
        style (str): 风格 (creative/analytical/practical)

    Returns:
        创意或想法列表
    """
    topic = arguments.get("topic", "")
    num_ideas = int(arguments.get("num_ideas", 5))
    style = arguments.get("style", "balanced")

    if not topic:
        return [{"type": "text", "text": "❌ 错误：topic 不能为空"}]

    prompt = f"""请为以下话题进行头脑风暴，风格为 {style}。

话题：{topic}

请提供至少 {num_ideas} 个创新的、具体的、可实施的想法或解决方案。

格式要求：
1. 想法 1：[标题] - [简要描述]
2. 想法 2：[标题] - [简要描述]
...

每个想法后请附加：
- 实施难度：低/中/高
- 预期效果：说明预期成果或影响"""

    return call_deepseek({
        "prompt": prompt,
        "task_type": "brainstorm",
        "temperature": 0.9,
        "max_tokens": 3000
    })


@server.call_tool()
def deepseek_explain(arguments: dict) -> list:
    """
    用 Deepseek 解释技术概念或代码

    Args:
        content (str): 要解释的内容
        level (str): 解释深度 (beginner/intermediate/advanced)
        examples (bool): 是否包含示例

    Returns:
        详细解释
    """
    content = arguments.get("content", "")
    level = arguments.get("level", "intermediate")
    examples = arguments.get("examples", True)

    if not content:
        return [{"type": "text", "text": "❌ 错误：content 不能为空"}]

    example_part = "请包括代码或实际示例。" if examples else ""

    prompt = f"""请用 {level} 级别解释以下内容。
{example_part}

内容：
{content}

要求：
- 清晰简洁
- 循序渐进
- 避免过度技术术语"""

    return call_deepseek({
        "prompt": prompt,
        "task_type": "explanation",
        "temperature": 0.5,
        "max_tokens": 2000
    })


@server.call_tool()
def get_deepseek_stats(arguments: dict) -> list:
    """
    获取 Deepseek 调用统计

    Returns:
        本会话的调用统计信息
    """
    log_file = LOG_DIR / "deepseek_calls.jsonl"

    if not log_file.exists():
        return [{"type": "text", "text": "📭 还没有调用记录"}]

    with open(log_file, "r", encoding="utf-8") as f:
        lines = f.readlines()

    total_calls = len(lines)
    total_tokens = 0
    task_types = {}

    for line in lines:
        entry = json.loads(line)
        total_tokens += entry.get("tokens_used", 0)
        task_type = entry.get("task_type", "unknown")
        task_types[task_type] = task_types.get(task_type, 0) + 1

    stats = f"""📊 Deepseek 调用统计

【总调用次数】{total_calls}
【总 Token 使用】{total_tokens}

【按任务类型分布】"""

    for task_type, count in sorted(task_types.items(), key=lambda x: x[1], reverse=True):
        stats += f"\n  - {task_type}: {count} 次"

    return [{"type": "text", "text": stats}]


@server.list_tools()
def list_tools() -> list:
    """列出所有可用的工具"""
    return [
        {
            "name": "call_deepseek",
            "description": "调用 Deepseek API 进行任意文本任务（分析、编程、规划等）",
            "inputSchema": {
                "type": "object",
                "properties": {
                    "prompt": {
                        "type": "string",
                        "description": "任务描述或问题（必须）"
                    },
                    "task_type": {
                        "type": "string",
                        "enum": ["analysis", "code-review", "planning", "documentation", "brainstorm", "general"],
                        "description": "任务类型，默认 general"
                    },
                    "temperature": {
                        "type": "number",
                        "description": "温度参数（0.0-1.0），越高越创意，默认 0.7",
                        "default": 0.7
                    },
                    "max_tokens": {
                        "type": "number",
                        "description": "最大生成 token 数，默认 2000",
                        "default": 2000
                    }
                },
                "required": ["prompt"]
            }
        },
        {
            "name": "deepseek_code_review",
            "description": "用 Deepseek 进行代码审查，提供优化建议",
            "inputSchema": {
                "type": "object",
                "properties": {
                    "code": {
                        "type": "string",
                        "description": "要审查的代码（必须）"
                    },
                    "language": {
                        "type": "string",
                        "description": "编程语言，如 python, java, javascript 等"
                    },
                    "focus_areas": {
                        "type": "string",
                        "description": "重点关注的方面（performance/security/style/bug 等）"
                    }
                },
                "required": ["code"]
            }
        },
        {
            "name": "deepseek_brainstorm",
            "description": "用 Deepseek 进行创意头脑风暴，生成想法",
            "inputSchema": {
                "type": "object",
                "properties": {
                    "topic": {
                        "type": "string",
                        "description": "头脑风暴的话题（必须）"
                    },
                    "num_ideas": {
                        "type": "number",
                        "description": "想要的想法数量，默认 5",
                        "default": 5
                    },
                    "style": {
                        "type": "string",
                        "enum": ["creative", "analytical", "practical", "balanced"],
                        "description": "风格选择"
                    }
                },
                "required": ["topic"]
            }
        },
        {
            "name": "deepseek_explain",
            "description": "用 Deepseek 解释技术概念或代码",
            "inputSchema": {
                "type": "object",
                "properties": {
                    "content": {
                        "type": "string",
                        "description": "要解释的内容（必须）"
                    },
                    "level": {
                        "type": "string",
                        "enum": ["beginner", "intermediate", "advanced"],
                        "description": "解释深度"
                    },
                    "examples": {
                        "type": "boolean",
                        "description": "是否包含示例，默认 true",
                        "default": True
                    }
                },
                "required": ["content"]
            }
        },
        {
            "name": "get_deepseek_stats",
            "description": "获取本会话 Deepseek 调用的统计信息"
        }
    ]


if __name__ == "__main__":
    import logging

    # 配置日志
    logging.basicConfig(level=logging.INFO)
    logger = logging.getLogger(__name__)

    logger.info("🚀 Deepseek MCP Server 启动中...")
    logger.info(f"📝 日志目录：{LOG_DIR}")
    logger.info(f"🤖 模型：{DEEPSEEK_MODEL}")

    # 启动服务器
    with stdio_server(server) as (read_stream, write_stream):
        logger.info("✅ Deepseek MCP Server 已启动")
        logger.info("等待 Claude 连接...")
