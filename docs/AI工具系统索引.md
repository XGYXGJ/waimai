# AI 工具系统文档索引

本系列文档设计了一套完整的 **AI 可调用业务工具系统**，使得 AI 大模型（Claude、ChatGPT、DeepSeek）可以直接调用外卖平台的核心业务功能，并在用户对话中动态弹出工具入口卡片。

---

## 📚 文档导航

### 1️⃣ [架构设计文档](./08-AI工具系统架构设计.md)
**适合**: 架构师、技术负责人、后端开发者

**主要内容**:
- 系统架构与设计目标
- DDD 分层包结构设计（domain、tools、infrastructure）
- 工具注册中心与执行引擎
- 核心工具清单（订单、支付、商户、骑手等）
- 前端卡片规范与渲染机制
- 安全与权限控制

**关键亮点**:
- ✅ 基于 DDD 的经典分层架构
- ✅ 工具化封装业务能力（订单、支付、退款等）
- ✅ 卡片化交互（订单详情卡片、退款表单卡片等）
- ✅ 权限校验与二次确认机制
- ✅ 完整的日志审计

---

### 2️⃣ [技术实现文档](./09-AI工具系统技术实现.md)
**适合**: 后端开发者、前端开发者

**主要内容**:
- 核心代码实现（注解、DTO、执行引擎）
- 工具实现示例（查询订单、申请退款、搜索商户）
- 前端卡片组件开发（Vue 3 + TypeScript）
- AI 对话集成
- 数据库表设计
- 单元测试与集成测试

**关键亮点**:
- ✅ 完整的 Java 实现代码
- ✅ 前端 Vue 组件库
- ✅ OpenAI Function Calling 集成
- ✅ 工具调用日志表设计
- ✅ 测试用例示例

---

### 3️⃣ [快速开始指南](./10-AI工具系统快速开始.md)
**适合**: 所有开发者、新手入门

**主要内容**:
- 30 分钟快速上手教程
- 常见场景快速实现（查询、操作、表单、搜索）
- 前端聊天组件集成
- 调试技巧与常见问题
- 最佳实践

**关键亮点**:
- ✅ 手把手教学（从 Hello World 到完整功能）
- ✅ 常见场景代码模板（即拷即用）
- ✅ 调试技巧（查看日志、Schema、调用统计）
- ✅ 常见问题 Q&A

---

## 🎯 核心概念速览

### 什么是 AI 工具系统？

传统方式:
```
用户: "我的订单什么时候能到？"
AI:   "请您打开订单页面查看，或提供订单号。"
```

AI 工具系统:
```
用户: "我的订单什么时候能到？"
AI:   [自动调用 query_order 工具]
      "您的订单正在配送中，预计 18:30 送达。骑手张师傅已接单。"
      [订单详情卡片]
        - 商户: 肯德基（天河店）
        - 金额: ¥68.5
        - [查看详情] [联系骑手] [申请退款]
```

### 核心组件

```
┌─────────────────────────────────────────────────────────┐
│                     用户对话界面                         │
│                (AI 助手 + 工具卡片)                      │
└─────────────┬───────────────────────────────────────────┘
              │
              ▼
┌─────────────────────────────────────────────────────────┐
│                  AI 对话网关 (Gateway)                   │
│               注入工具定义 → AI 决策调用                 │
└─────────────┬───────────────────────────────────────────┘
              │
              ▼
┌─────────────────────────────────────────────────────────┐
│               工具执行引擎 (Tool Executor)               │
│          权限校验 → 参数验证 → 调用业务服务             │
└─────────────┬───────────────────────────────────────────┘
              │
              ▼
┌─────────────────────────────────────────────────────────┐
│            核心业务层 (Service Layer)                    │
│      OrderService | PaymentService | ...                │
└─────────────────────────────────────────────────────────┘
```

### 工具示例

#### 1. 查询订单工具
```java
@AiTool(
    name = "query_order",
    description = "查询订单详情，包括订单状态、商品列表、配送信息等",
    requiredRoles = {"USER"},
    cardType = "order_detail"
)
public ToolResponse execute(ToolRequest request) {
    Long orderId = request.getLong("orderId");
    Map<String, Object> orderDetail = orderService.detail(userId, orderId);
    CardData card = buildOrderCard(orderDetail);
    return ToolResponse.success(orderDetail, card);
}
```

#### 2. 申请退款工具
```java
@AiTool(
    name = "apply_refund",
    description = "为订单申请退款，需要提供退款原因",
    requiredRoles = {"USER"},
    requiresConfirmation = true, // 需要二次确认
    cardType = "refund_form"
)
public ToolResponse execute(ToolRequest request) {
    // 实现逻辑...
}
```

---

## 🚀 快速开始

### 步骤 1: 创建工具（5 分钟）
```java
@Component
public class MyTool {
    @AiTool(name = "my_tool", description = "...")
    public ToolResponse execute(ToolRequest request) {
        // 业务逻辑
        return ToolResponse.success(data, card);
    }
}
```

### 步骤 2: 测试工具（5 分钟）
```bash
curl -X POST http://localhost:8080/api/ai-tools/execute \
  -H "Content-Type: application/json" \
  -d '{"toolName": "my_tool", "args": {...}}'
```

### 步骤 3: 集成到 AI（10 分钟）
```java
// 获取所有工具的 OpenAI Function Schema
List<Map<String, Object>> tools = toolRegistry.toOpenAIFunctions();

// 调用 AI（会自动决策调用工具）
AiResponse response = aiClient.chat(userMessage, tools);
```

### 步骤 4: 前端展示卡片（10 分钟）
```vue
<CardRenderer :card="response.card" @action="handleAction" />
```

**详细步骤**: 参见 [快速开始指南](./10-AI工具系统快速开始.md)

---

## 📦 核心工具清单

### 订单工具（Order Tools）
- `query_order` - 查询订单详情
- `list_my_orders` - 查询我的订单列表
- `cancel_order` - 取消订单
- `apply_refund` - 申请退款
- `track_order` - 追踪订单（骑手位置）

### 支付工具（Payment Tools）
- `query_payment` - 查询支付状态
- `retry_payment` - 重新支付

### 商户工具（Merchant Tools）
- `search_merchants` - 搜索附近商户
- `get_merchant_detail` - 获取商户详情
- `get_menu` - 获取商户菜单

### 骑手工具（Rider Tools）
- `track_rider` - 追踪骑手实时位置
- `notify_rider` - 催单

### 地址工具（Address Tools）
- `list_addresses` - 查询我的收货地址
- `add_address` - 添加新地址
- `update_address` - 修改地址
- `delete_address` - 删除地址

---

## 🎨 前端卡片类型

### 1. 订单详情卡片（order_detail）
显示订单状态、商品列表、配送信息，附带操作按钮（查看详情、申请退款、联系骑手）

### 2. 退款表单卡片（refund_form）
让用户选择退款原因并提交退款申请

### 3. 商户列表卡片（merchant_list）
显示附近商户，包含距离、评分、配送费等信息

### 4. 骑手追踪卡片（rider_track_map）
实时显示骑手位置和预计送达时间

### 5. 地址列表卡片（address_list）
显示用户的收货地址列表，支持编辑和删除

---

## 🔐 安全与权限

### 1. 身份验证
所有工具调用必须携带有效的 JWT Token

### 2. 角色权限
```java
@AiTool(
    requiredRoles = {"USER"}  // 需要 USER 角色
)
```

### 3. 二次确认
高风险操作（退款、取消订单）需要用户明确确认

### 4. 日志审计
所有工具调用记录到数据库，包含用户、参数、结果、耗时

---

## 📊 技术栈

| 层次 | 技术 |
|------|------|
| 后端框架 | Spring Boot 3.x |
| 注解扫描 | Spring Context |
| 参数验证 | JSR-303 |
| JSON 处理 | Jackson |
| AI 模型 | DeepSeek / OpenAI / Claude |
| 前端框架 | Vue 3 + TypeScript |
| 卡片渲染 | 自定义 Vue 组件 |

---

## 🎓 推荐阅读路径

### 路径 1: 架构师/技术负责人
1. [架构设计文档](./08-AI工具系统架构设计.md) - 了解整体架构
2. [技术实现文档](./09-AI工具系统技术实现.md) - 查看核心代码
3. [快速开始指南](./10-AI工具系统快速开始.md) - 快速验证可行性

### 路径 2: 后端开发者
1. [快速开始指南](./10-AI工具系统快速开始.md) - 30 分钟上手
2. [技术实现文档](./09-AI工具系统技术实现.md) - 深入理解实现
3. [架构设计文档](./08-AI工具系统架构设计.md) - 理解设计思路

### 路径 3: 前端开发者
1. [快速开始指南](./10-AI工具系统快速开始.md) - 了解整体流程
2. [技术实现文档](./09-AI工具系统技术实现.md) §三 - 前端集成部分
3. [架构设计文档](./08-AI工具系统架构设计.md) §六 - 前端卡片规范

---

## 🤝 贡献与反馈

如有问题或建议，请：
1. 查看 [常见问题](./10-AI工具系统快速开始.md#五常见问题)
2. 查看工具调用日志表 `tool_call_log`
3. 联系项目维护者

---

**文档版本**: v1.0  
**最后更新**: 2026-12-02  
**作者**: AI 架构师 + 人工审核  
**项目**: 多端智能外卖点餐平台
