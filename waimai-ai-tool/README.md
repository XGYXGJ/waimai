# AI Tool System Core Module

## Overview

`waimai-ai-tool` 是一个独立的子模块，包含 AI 工具系统的核心框架：
- 工具注册中心（Tool Registry）
- 工具执行引擎（Tool Executor）
- 标准 DTO 定义
- API 控制器
- 日志记录

## Module Structure

```
waimai-ai-tool/
├── src/main/java/com/waimai/ai/tool/
│   ├── annotation/
│   │   └── AiTool.java              # 工具注解
│   ├── config/
│   │   ├── AiToolAutoConfiguration.java
│   │   └── MyBatisPlusConfig.java
│   ├── controller/
│   │   └── ToolController.java      # API 入口
│   ├── core/
│   │   ├── ToolRegistry.java        # 工具注册中心
│   │   └── ToolDefinition.java      # 工具定义
│   ├── dto/
│   │   ├── ToolRequest.java         # 请求 DTO
│   │   ├── ToolResponse.java        # 响应 DTO
│   │   └── CardData.java            # 卡片 DTO
│   ├── entity/
│   │   └── ToolCallLog.java         # 日志实体
│   ├── mapper/
│   │   └── ToolCallLogMapper.java
│   └── service/
│       └── ToolExecutor.java        # 工具执行引擎
└── pom.xml
```

## API Endpoints

### 1. 执行工具
```
POST /api/ai-tools/execute

Request Body:
{
  "toolName": "query_order",
  "args": {
    "orderId": 12345
  },
  "userId": 1001,
  "sessionId": "sess_abc123",
  "confirmed": false
}

Response:
{
  "success": true,
  "data": { /* 业务数据 */ },
  "card": { /* 卡片数据 */ },
  "message": "操作成功",
  "errorCode": null
}
```

### 2. 查询工具列表
```
GET /api/ai-tools/list

Response:
{
  "total": 15,
  "tools": [
    {
      "name": "query_order",
      "description": "查询订单详情...",
      "requiredRoles": ["USER"],
      "requiresConfirmation": false,
      "cardType": "order_detail"
    },
    ...
  ]
}
```

### 3. 获取 OpenAI Function Schema
```
GET /api/ai-tools/openai-functions

Response:
[
  {
    "name": "query_order",
    "description": "查询订单详情...",
    "parameters": {
      "type": "object",
      "properties": {
        "orderId": { "type": "number" }
      },
      "required": ["orderId"]
    }
  },
  ...
]
```

### 4. 获取单个工具信息
```
GET /api/ai-tools/{toolName}

Response:
{
  "name": "query_order",
  "description": "查询订单详情...",
  "requiredRoles": ["USER"],
  "requiresConfirmation": false,
  "cardType": "order_detail"
}
```

### 5. 获取工具统计
```
GET /api/ai-tools/stats

Response:
{
  "totalTools": 15,
  "toolNames": ["query_order", "apply_refund", ...]
}
```

## Usage

### 1. 创建工具类

```java
@Component
@RequiredArgsConstructor
public class QueryOrderTool {
    
    private final OrderService orderService;
    
    @AiTool(
        name = "query_order",
        description = "查询订单详情...",
        requiredRoles = {"USER"},
        cardType = "order_detail"
    )
    public ToolResponse execute(ToolRequest request) {
        Long orderId = request.getLong("orderId");
        Map<String, Object> orderDetail = orderService.detail(request.getUserId(), orderId);
        
        CardData card = CardData.builder()
            .cardType("order_detail")
            .title("订单 #" + orderId)
            .data(orderDetail)
            .build();
        
        return ToolResponse.success(orderDetail, card);
    }
}
```

### 2. 注册模块依赖

在 `waimai-server/pom.xml` 中添加：

```xml
<dependency>
    <groupId>com.waimai</groupId>
    <artifactId>waimai-ai-tool</artifactId>
    <version>1.0.0</version>
</dependency>
```

### 3. 启用自动配置

在主应用类中添加：

```java
@SpringBootApplication
@ComponentScan(basePackages = {
    "com.waimai",
    "com.waimai.ai.tool"
})
public class WaimaiApplication {
    public static void main(String[] args) {
        SpringApplication.run(WaimaiApplication.class, args);
    }
}
```

## Database

### Create Table

```sql
CREATE TABLE tool_call_log (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    tool_name VARCHAR(50) NOT NULL COMMENT '工具名称',
    user_id BIGINT COMMENT '调用用户ID',
    session_id VARCHAR(64) COMMENT '会话ID',
    args TEXT COMMENT '调用参数（JSON）',
    result TEXT COMMENT '返回结果（JSON）',
    success TINYINT(1) NOT NULL COMMENT '是否成功',
    error_message VARCHAR(500) COMMENT '错误信息',
    duration BIGINT COMMENT '执行耗时（毫秒）',
    created_at DATETIME NOT NULL COMMENT '调用时间',
    
    INDEX idx_tool_name (tool_name),
    INDEX idx_user_id (user_id),
    INDEX idx_created_at (created_at)
) COMMENT 'AI工具调用日志';
```

## Key Features

1. **自动注册**: 通过 `@AiTool` 注解自动扫描和注册工具
2. **权限校验**: 支持基于角色的权限控制
3. **二次确认**: 高风险操作（退款、取消）需要用户确认
4. **卡片渲染**: 返回结构化的卡片数据用于前端渲染
5. **完整日志**: 记录所有工具调用的参数、结果、耗时
6. **OpenAI 兼容**: 生成符合 OpenAI Function Calling 规范的 Schema

## Notes

- `waimai-ai-tool` 是一个通用的框架模块，不依赖任何业务逻辑
- 具体的工具实现应该放在 `waimai-server` 中
- 日志记录是异步的，不会阻塞工具执行
- 权限校验需要上层调用方实现具体的用户权限检查

## 参数声明、内部密钥与日志

- **参数声明**：在 `@AiTool(params = {@AiParam(...)})` 中声明参数名、类型（string/integer/number/boolean/object）、说明、是否必填。`/api/ai-tools/openai-functions` 据此生成 `properties` 与 `required`，执行前据此校验。
- **参数校验**：必填缺失或类型不符时返回 `errorCode=INVALID_PARAMS`，`message` 中列出具体参数，LLM 可据此补全后重试。
- **内部密钥**：配置 `waimai.ai-tool.internal-key`（环境变量 `AI_TOOL_INTERNAL_KEY`）后，`/api/ai-tools/**` 要求请求头 `X-Internal-Key`，缺失或错误返回 401。留空则不校验（仅限本地开发），启动时输出警告。生产配置 `application-prod.yml` 未提供该变量时启动失败。
- **调用日志**：`tool_call_log` 由专用线程池异步写入，写入失败只记录日志，不影响工具响应。
