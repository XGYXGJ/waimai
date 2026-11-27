# 部署指南：Deepseek MCP Server

**生成日期**：2026-11-27  
**目标**：让 Claude 能直接调用本机的 Deepseek API  
**部署时间**：5-10 分钟  

---

## 一、部署前检查清单

- [ ] Python 3.8+ 已安装
- [ ] Claude Desktop 已安装（最新版本）
- [ ] 网络连接正常
- [ ] 有管理员权限（可能需要）

**检查 Python**：
```powershell
python --version
```

---

## 二、部署步骤（4 步）

### 步骤 1️⃣：安装依赖

打开 PowerShell 或 CMD，进入项目目录：

```powershell
cd C:\Users\DOGorGOD\waimai
pip install -r requirements.txt
```

**预期输出**：
```
Collecting mcp==0.5.0
...
Successfully installed mcp-0.5.0 httpx-0.24.0
```

### 步骤 2️⃣：验证 MCP Server

运行 MCP Server 测试：

```powershell
python mcp_server.py
```

**预期输出**：
```
INFO:__main__:🚀 Deepseek MCP Server 启动中...
INFO:__main__:📝 日志目录：C:\Users\DOGorGOD\waimai\mcp_logs
INFO:__main__:🤖 模型：deepseek-flash
INFO:__main__:✅ Deepseek MCP Server 已启动
INFO:__main__:等待 Claude 连接...
```

**按 Ctrl+C 停止**（这只是测试）

### 步骤 3️⃣：配置 Claude Desktop

编辑 Claude Desktop 配置文件：

**路径**：`%APPDATA%\Claude\claude_desktop_config.json`

**快速打开**（PowerShell）：
```powershell
# 查看是否存在
Test-Path $env:APPDATA\Claude\claude_desktop_config.json

# 编辑配置文件
notepad $env:APPDATA\Claude\claude_desktop_config.json
```

**或手动路径**：
```
C:\Users\DOGorGOD\AppData\Roaming\Claude\claude_desktop_config.json
```

**修改内容**：

如果文件不存在，创建新文件，内容如下：

```json
{
  "mcpServers": {
    "deepseek-mcp": {
      "command": "python",
      "args": ["C:\\Users\\DOGorGOD\\waimai\\mcp_server.py"]
    }
  }
}
```

**如果文件已存在**，找到 `"mcpServers"` 部分，添加上面的 `"deepseek-mcp"` 块。

**完整示例**（如果有其他 MCP）：
```json
{
  "mcpServers": {
    "some-other-server": { ... },
    "deepseek-mcp": {
      "command": "python",
      "args": ["C:\\Users\\DOGorGOD\\waimai\\mcp_server.py"]
    }
  }
}
```

**保存文件**（Ctrl+S）

### 步骤 4️⃣：重启 Claude Desktop

1. **完全关闭** Claude Desktop（不是最小化）
   - 点击关闭按钮
   - 或在系统托盘中右键 → 退出

2. **等待 10 秒**

3. **重新打开** Claude Desktop

4. **检查工具是否加载**
   - 打开新对话
   - 在工具栏或菜单中应该能看到 Deepseek 相关的工具
   - 或者直接尝试使用（见下面的测试）

---

## 三、测试（验证部署成功）

### 测试 1：基础调用

在 Claude 中发送：

```
用 Deepseek 分析一下这个问题：
如何优化 Python 代码的性能？
```

**预期结果**：
- Claude 自动调用 Deepseek
- 返回详细的性能优化建议
- 显示 `✅ Deepseek 执行完成`

### 测试 2：代码审查

```
用 Deepseek 审查这段 Java 代码：

public class InventoryService {
    public synchronized void updateInventory(int dishId, int quantity) {
        int current = getFromDB(dishId);
        setToDB(dishId, current - quantity);
    }
}
```

**预期结果**：
- Deepseek 返回代码审查意见
- 指出并发问题、性能问题等

### 测试 3：头脑风暴

```
用 Deepseek 为外卖系统的库存优化进行头脑风暴，给出 5 个创新想法。
```

### 测试 4：查看统计

```
告诉我 Deepseek 的调用统计
```

**预期结果**：
显示调用次数、Token 使用量等

---

## 四、可用的工具

部署后，你可以使用以下工具：

### 工具 1️⃣：通用 Deepseek 调用

```
用 Deepseek 进行分析/规划/编程等任何任务
```

**参数**：
- `prompt`：任务描述（必须）
- `task_type`：analysis / code-review / planning / documentation / brainstorm / general
- `temperature`：0.0-1.0（越高越创意，默认 0.7）
- `max_tokens`：最大生成数，默认 2000

### 工具 2️⃣：代码审查

```
用 Deepseek 审查 Java 代码，重点关注安全性
```

**参数**：
- `code`：代码（必须）
- `language`：python / java / javascript 等
- `focus_areas`：performance / security / style / bug

### 工具 3️⃣：头脑风暴

```
为 [话题] 进行头脑风暴，生成 10 个想法
```

**参数**：
- `topic`：话题（必须）
- `num_ideas`：想法数量
- `style`：creative / analytical / practical / balanced

### 工具 4️⃣：解释概念

```
用 Deepseek 解释 Redis 缓存机制（中等难度）
```

**参数**：
- `content`：内容（必须）
- `level`：beginner / intermediate / advanced
- `examples`：是否包含示例（true / false）

### 工具 5️⃣：查看统计

```
告诉我 Deepseek 的统计信息
```

---

## 五、常见问题排查

### ❌ 问题 1：「命令未找到：python」

**原因**：Python 未安装或未添加到 PATH

**解决**：
```powershell
# 检查是否安装
python --version

# 如果显示"未找到"，安装 Python
# 访问 https://www.python.org/downloads
# 安装时勾选 "Add Python to PATH"
```

### ❌ 问题 2：「ModuleNotFoundError: No module named 'mcp'」

**原因**：依赖未安装

**解决**：
```powershell
pip install mcp httpx
```

### ❌ 问题 3：「Deepseek API 401 Unauthorized」

**原因**：API Key 错误

**解决**：
1. 检查 `mcp_server.py` 中的 `DEEPSEEK_API_KEY` 是否正确
2. 确保 Key 没有被复制错误（特别是开头的 `sk-`）
3. 可登录 https://platform.deepseek.com 验证 Key

### ❌ 问题 4：Claude Desktop 中看不到 Deepseek 工具

**原因**：配置未生效或路径错误

**解决**：
1. 检查 `claude_desktop_config.json` 是否保存成功
2. 确认路径 `C:\Users\DOGorGOD\waimai\mcp_server.py` 存在
3. 完全关闭 Claude Desktop（不是最小化）
4. 等待 10 秒后重新打开
5. 若还是不行，查看 Claude Desktop 的日志

**查看日志**（Windows）：
```powershell
# Claude 日志通常在
$env:APPDATA\Claude\logs
# 或
~\AppData\Local\Claude\logs
```

### ❌ 问题 5：Deepseek 调用超时

**原因**：网络问题或 Deepseek 服务繁忙

**解决**：
- 检查网络连接
- 增加 timeout（在 mcp_server.py 中修改 `timeout=60` 为更大值）
- 过几分钟后重试

### ❌ 问题 6：「Connection refused」

**原因**：MCP Server 未启动或配置路径错误

**解决**：
1. 确保 `mcp_server.py` 在正确的路径
2. 手动运行测试：`python C:\Users\DOGorGOD\waimai\mcp_server.py`
3. 看是否有错误信息

---

## 六、文件清单

| 文件 | 路径 | 用途 |
|-----|------|------|
| `mcp_server.py` | `C:\Users\DOGorGOD\waimai\` | MCP 服务主程序 |
| `requirements.txt` | `C:\Users\DOGorGOD\waimai\` | Python 依赖 |
| `claude_desktop_config.json` | `%APPDATA%\Claude\` | Claude 配置 |
| `mcp_logs/` | `C:\Users\DOGorGOD\waimai\mcp_logs\` | 自动生成的日志目录 |

---

## 七、日志文件

调用记录自动保存在：

```
C:\Users\DOGorGOD\waimai\mcp_logs\deepseek_calls.jsonl
```

**格式**（每行一条）：
```json
{"timestamp": "2026-11-27T...", "task_type": "analysis", "tokens_used": 125}
```

---

## 八、高级配置（可选）

### 修改默认参数

编辑 `mcp_server.py`，找到这些行修改：

```python
DEEPSEEK_API_KEY = "***REMOVED***"  # 修改 API Key
DEEPSEEK_BASE_URL = "https://api.deepseek.com"  # 修改 API 地址
DEEPSEEK_MODEL = "deepseek-flash"  # 修改模型（deepseek-coder 等）
```

### 修改超时时间

在 `call_deepseek` 函数中：

```python
client = httpx.Client(timeout=60)  # 修改为其他值（如 120）
```

---

## 九、成功标志 ✅

部署成功的标志：

✅ `pip install` 成功，无错误  
✅ `python mcp_server.py` 能启动  
✅ Claude Desktop 重启后无报错  
✅ Claude 中能看到 Deepseek 工具选项  
✅ 能成功调用 Deepseek 并返回结果  
✅ `mcp_logs/deepseek_calls.jsonl` 中有调用记录  

---

## 十、下一步使用

部署完成后，你可以：

1. **让 Claude 分析代码**
   ```
   用 Deepseek 审查我的订单处理逻辑
   ```

2. **让 Claude 规划项目**
   ```
   用 Deepseek 为库存优化设计一个实施方案
   ```

3. **让 Claude 进行头脑风暴**
   ```
   为推荐系统优化进行头脑风暴
   ```

4. **让 Claude 解释技术概念**
   ```
   用 Deepseek 解释 Deepseek-flash 模型的工作原理
   ```

---

## 总结

| 步骤 | 操作 | 时间 |
|-----|------|------|
| 1 | `pip install -r requirements.txt` | 1 分钟 |
| 2 | `python mcp_server.py` 验证 | 1 分钟 |
| 3 | 编辑 Claude 配置文件 | 2 分钟 |
| 4 | 重启 Claude Desktop | 1 分钟 |
| 5 | 测试调用 | 2 分钟 |
| **总计** | | **7 分钟** |

---

**部署完成后，Claude 就能直接调用你的 Deepseek API 了！** 🚀

有任何问题，查看本指南的「常见问题排查」部分。
