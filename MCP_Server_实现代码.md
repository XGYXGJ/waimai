# MCP Server 实现方案（已调整）
# Deepseek 官方 API + WorkBuddy 本地任务管理

**生成日期**：2026-11-27  
**用户反馈**：Deepseek 使用官方 API，WorkBuddy 无接口  
**调整方案**：创建混合型 MCP Server

---

## 一、情况说明

### 实际情况

| 工具 | 类型 | 访问方式 | 状态 |
|------|------|--------|------|
| **Deepseek** | 官方 API | https://api.deepseek.com | ✅ 可集成 |
| **WorkBuddy** | 腾讯 AI 客户端 | 无 API/接口 | ⚠️ 只能手动 |

### API 信息

```yaml
deepseek:
  base_url: "https://api.deepseek.com"
  model: "deepseek-flash"
  api_key: "***REMOVED***"
  capabilities:
    - 文本生成与分析
    - 代码编写与审查
    - 项目规划与文档
```

---

## 二、调整后的方案

由于 WorkBuddy 没有 API，采用**混合型策略**：

### 策略 A：Deepseek 完全自动化 + WorkBuddy 本地任务追踪

```
Claude MCP Server
├── Tool 1: 调用 Deepseek API
│   └─ 完全自动化，无需人工干预
│
└── Tool 2: 本地任务管理（模拟 WorkBuddy）
    ├─ 创建任务 (dispatch_task)
    ├─ 查询任务状态 (get_task_status)
    ├─ 更新任务 (update_task)
    └─ 任务存储：本地 JSON / SQLite 数据库
```

**工作流**：
```
Claude：「帮我用 Deepseek 分析库存问题」
  ↓
Claude 调用 MCP → 自动调用 Deepseek API → 返回分析结果
  ↓
Claude：「创建一个工作任务」
  ↓
Claude 调用 MCP → 本地任务数据库记录任务
  ↓
你在 WorkBuddy 中手动创建或复制这个任务
```

### 策略 B：完全自动化 + WorkBuddy UI 自动化（高风险）

```
缺点：
- WorkBuddy UI 变化易导致自动化失败
- 维护成本高
不推荐用于生产环境
```

---

## 三、推荐方案详设（策略 A）

### 3.1 MCP Server 结构

```python
# mcp_server.py
import httpx
import json
from pathlib import Path
from datetime import datetime
from mcp.server import Server
from mcp.types import TextContent

server = Server("waimai-local-tools")

# ============ Deepseek 相关 ============

DEEPSEEK_API_KEY = "***REMOVED***"
DEEPSEEK_BASE_URL = "https://api.deepseek.com"
DEEPSEEK_MODEL = "deepseek-flash"

@server.tool()
def call_deepseek(prompt: str, task_type: str = "analysis") -> str:
    """
    调用 Deepseek API 进行工作
    
    Parameters:
    - prompt: 任务描述或问题
    - task_type: 任务类型 (analysis/code-review/planning/documentation)
    
    Returns:
    - Deepseek 的执行结果
    """
    try:
        client = httpx.Client()
        response = client.post(
            f"{DEEPSEEK_BASE_URL}/chat/completions",
            headers={"Authorization": f"Bearer {DEEPSEEK_API_KEY}"},
            json={
                "model": DEEPSEEK_MODEL,
                "messages": [{"role": "user", "content": prompt}],
                "temperature": 0.7,
                "max_tokens": 2000
            },
            timeout=30
        )
        
        if response.status_code != 200:
            return f"❌ Deepseek API 错误: {response.status_code}\n{response.text}"
        
        data = response.json()
        result = data["choices"][0]["message"]["content"]
        
        # 记录到本地日志
        log_deepseek_call(prompt, result, task_type)
        
        return f"""✅ Deepseek 执行完成

【任务类型】{task_type}
【输入】{prompt[:100]}...
【输出】
{result}"""
        
    except Exception as e:
        return f"❌ 调用失败: {str(e)}"


# ============ 本地任务管理（WorkBuddy 替代）============

TASKS_DB = Path("./local_tasks.json")

def load_tasks():
    """从本地加载任务"""
    if TASKS_DB.exists():
        return json.loads(TASKS_DB.read_text(encoding='utf-8'))
    return {"tasks": [], "next_id": 1}

def save_tasks(data):
    """保存任务到本地"""
    TASKS_DB.write_text(json.dumps(data, ensure_ascii=False, indent=2), encoding='utf-8')

@server.tool()
def dispatch_task(title: str, description: str, priority: str = "normal", assignee: str = "WorkBuddy") -> str:
    """
    派发一个任务（本地管理，可同步到 WorkBuddy）
    
    Parameters:
    - title: 任务标题
    - description: 任务描述
    - priority: 优先级 (low/normal/high)
    - assignee: 分配给谁 (默认 WorkBuddy)
    
    Returns:
    - 任务 ID 和摘要
    """
    data = load_tasks()
    task_id = data["next_id"]
    data["next_id"] += 1
    
    task = {
        "id": task_id,
        "title": title,
        "description": description,
        "priority": priority,
        "assignee": assignee,
        "status": "created",
        "created_at": datetime.now().isoformat(),
        "updated_at": datetime.now().isoformat()
    }
    
    data["tasks"].append(task)
    save_tasks(data)
    
    return f"""✅ 任务已派发

【任务 ID】{task_id}
【标题】{title}
【优先级】{priority}
【分配给】{assignee}
【状态】已创建

📋 下一步：
1. 打开 WorkBuddy
2. 创建新任务，标题：{title}
3. 描述：{description}
4. 或复制以下 JSON 配置到 WorkBuddy：
```
{json.dumps(task, ensure_ascii=False, indent=2)}
```
"""

@server.tool()
def get_task_status(task_id: int) -> str:
    """查询任务状态"""
    data = load_tasks()
    for task in data["tasks"]:
        if task["id"] == task_id:
            return f"""📌 任务 #{task_id} 状态

【标题】{task['title']}
【状态】{task['status']}
【优先级】{task['priority']}
【创建时间】{task['created_at']}
【最后更新】{task['updated_at']}
【描述】{task['description']}"""
    
    return f"❌ 任务 #{task_id} 未找到"

@server.tool()
def update_task_status(task_id: int, status: str, notes: str = "") -> str:
    """
    更新任务状态
    
    Parameters:
    - task_id: 任务 ID
    - status: 新状态 (created/in_progress/completed/blocked)
    - notes: 备注
    """
    data = load_tasks()
    for task in data["tasks"]:
        if task["id"] == task_id:
            task["status"] = status
            task["updated_at"] = datetime.now().isoformat()
            if notes:
                task["notes"] = notes
            save_tasks(data)
            return f"✅ 任务 #{task_id} 状态已更新为：{status}"
    
    return f"❌ 任务 #{task_id} 未找到"

@server.tool()
def list_tasks(status_filter: str = None) -> str:
    """列出所有任务"""
    data = load_tasks()
    tasks = data["tasks"]
    
    if status_filter:
        tasks = [t for t in tasks if t["status"] == status_filter]
    
    if not tasks:
        return "📭 没有任务"
    
    output = "📋 任务列表\n\n"
    for task in tasks:
        output += f"[#{task['id']}] {task['title']}\n"
        output += f"  状态: {task['status']} | 优先级: {task['priority']}\n"
        output += f"  创建: {task['created_at']}\n\n"
    
    return output

# ============ 日志记录 ============

def log_deepseek_call(prompt: str, result: str, task_type: str):
    """记录 Deepseek 调用日志"""
    log_file = Path("./deepseek_calls.log")
    log_entry = {
        "timestamp": datetime.now().isoformat(),
        "task_type": task_type,
        "prompt_length": len(prompt),
        "result_length": len(result)
    }
    
    if log_file.exists():
        logs = json.loads(log_file.read_text(encoding='utf-8'))
    else:
        logs = []
    
    logs.append(log_entry)
    log_file.write_text(json.dumps(logs, indent=2, ensure_ascii=False), encoding='utf-8')

@server.tool()
def get_work_summary() -> str:
    """获取本周工作总结"""
    deepseek_log = Path("./deepseek_calls.log")
    tasks_data = load_tasks()
    
    deepseek_count = 0
    if deepseek_log.exists():
        logs = json.loads(deepseek_log.read_text(encoding='utf-8'))
        deepseek_count = len(logs)
    
    task_count = len(tasks_data["tasks"])
    completed_count = len([t for t in tasks_data["tasks"] if t["status"] == "completed"])
    
    return f"""📊 工作总结

【Deepseek 调用】{deepseek_count} 次
【创建任务】{task_count} 个
【已完成】{completed_count} 个
【进行中】{len([t for t in tasks_data["tasks"] if t["status"] == "in_progress"])} 个

详情查看：
- ./deepseek_calls.log
- ./local_tasks.json"""
```

---

## 四、安装与配置步骤

### 4.1 创建 MCP Server 文件

**目录结构**：
```
C:\Users\DOGorGOD\waimai-mcp\
├── mcp_server.py          # 主程序
├── requirements.txt       # 依赖
├── README.md              # 文档
├── local_tasks.json       # 任务数据库（自动生成）
└── deepseek_calls.log     # 调用日志（自动生成）
```

### 4.2 创建 requirements.txt

```
httpx==0.24.0
mcp==0.5.0
```

### 4.3 安装依赖

```bash
cd C:\Users\DOGorGOD\waimai-mcp
pip install -r requirements.txt
```

### 4.4 配置 Claude Desktop

编辑：`%APPDATA%\Claude\claude_desktop_config.json`

添加：
```json
{
  "mcpServers": {
    "waimai-local-tools": {
      "command": "python",
      "args": ["C:\\Users\\DOGorGOD\\waimai-mcp\\mcp_server.py"]
    }
  }
}
```

### 4.5 重启 Claude Desktop

关闭后重新打开 Claude Desktop。

---

## 五、使用示例

### 场景 1：用 Deepseek 分析技术问题

```
我：「帮我用 Deepseek 分析外卖系统的库存一致性问题」

Claude：
  → 调用 call_deepseek(prompt="分析库存问题", task_type="analysis")
  → Deepseek API 返回详细分析
  → Claude 展示结果

输出示例：
✅ Deepseek 执行完成
【任务类型】analysis
【输入】分析外卖系统的库存...
【输出】
库存一致性问题主要包括：
1. Redis 与 DB 不同步...
2. 并发更新冲突...
...
```

### 场景 2：派发工作任务

```
我：「创建一个库存优化的项目任务」

Claude：
  → 调用 dispatch_task(title="库存优化", description="...", priority="high")
  → 任务保存到本地
  → Claude 给出复制指南

输出：
✅ 任务已派发
【任务 ID】1
【标题】库存优化
【优先级】high
【分配给】WorkBuddy

📋 下一步：
1. 打开 WorkBuddy
2. 创建新任务
3. 或复制以下 JSON...
```

### 场景 3：查询和更新任务

```
我：「更新任务 1 为进行中」

Claude：
  → 调用 update_task_status(task_id=1, status="in_progress")
  → 本地数据库更新
  → 返回确认

输出：
✅ 任务 #1 状态已更新为：in_progress
```

### 场景 4：获取工作总结

```
我：「给我这周的工作总结」

Claude：
  → 调用 get_work_summary()
  → 收集 Deepseek 调用记录 + 任务统计
  → 生成摘要

输出：
📊 工作总结
【Deepseek 调用】12 次
【创建任务】8 个
【已完成】3 个
【进行中】2 个
```

---

## 六、WorkBuddy 集成流程

由于 WorkBuddy 没有 API，采用**手动+本地追踪**的模式：

```
Claude MCP         本地数据库       WorkBuddy
  ║                   ║               ║
  ╠─→ dispatch_task ──→ 保存到 JSON   ║
  ║                   ║               ║
  ║                   ╚──→ (你复制) ──→ 手动创建任务
  ║                                   ║
  ║   get_task_status ←──────────── (你更新状态)
  ║                   │
  ║                   └→ 更新本地 JSON
  ║
  └─→ 展示任务状态和进度
```

**步骤**：
1. Claude 派发任务 → 本地 `local_tasks.json` 记录
2. 你看到任务细节 → 打开 WorkBuddy 创建或复制
3. 在 WorkBuddy 中完成工作 → 返回告诉 Claude
4. Claude 调用 `update_task_status` 更新进度
5. 下次查询时显示最新状态

---

## 七、文件清单

| 文件 | 用途 | 自动生成 |
|-----|------|--------|
| `mcp_server.py` | MCP 服务主程序 | 否，需手动创建 |
| `requirements.txt` | Python 依赖 | 否，需手动创建 |
| `local_tasks.json` | 任务数据库 | ✅ 是，第一次运行自动生成 |
| `deepseek_calls.log` | Deepseek 调用日志 | ✅ 是，第一次调用自动生成 |

---

## 八、成本与时间

| 项 | 说明 |
|----|------|
| **配置时间** | 5-10 分钟 |
| **测试时间** | 5 分钟 |
| **Deepseek API 费用** | 按官方计费（非常便宜，flash 模型最低档） |
| **WorkBuddy** | 腾讯免费版本 |
| **一次配置，长期使用** | ✅ 是 |

---

## 九、故障排除

### 问题 1：MCP Server 无法启动

```bash
# 检查 Python
python --version

# 检查依赖
pip list | grep mcp
pip list | grep httpx

# 查看错误日志
python mcp_server.py
```

### 问题 2：Deepseek API 返回 401

```
原因：API Key 错误或过期
解决：
1. 登录 https://platform.deepseek.com
2. 检查 API Key 是否正确
3. 更新 mcp_server.py 中的 DEEPSEEK_API_KEY
```

### 问题 3：本地任务 JSON 损坏

```bash
# 重置任务数据库
rm local_tasks.json
# 重启 Claude Desktop
```

---

## 十、下一步

🚀 **现在你可以**：
1. 复制上面的 `mcp_server.py` 代码
2. 创建 `requirements.txt`
3. 按步骤 4 安装配置
4. 重启 Claude Desktop
5. 开始使用！

**我可以帮你**：
- ✅ 完整的 MCP 代码（上面已提供）
- ✅ 配置文件模板
- ✅ 测试和调试
- ✅ 扩展功能（如邮件通知、Webhook 等）

---

**准备好了吗？告诉我你是否需要我生成完整的文件代码** 📦
