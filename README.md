# 基于 Spring Boot 与 Vue 的智能外卖点餐平台

> 本科毕业论文（设计）配套工程 —— 覆盖 **用户端 / 骑手端 / 商户端 / 管理端** 四端实时协同，融合 **多路召回个性化推荐、竞价排名与流量归因、大模型 Function Calling 智能客服与多级降级** 的全栈外卖点餐平台。

![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.2.5-6DB33F?style=flat-square&logo=springboot&logoColor=white)
![Java](https://img.shields.io/badge/Java-17%2F21-ED8B00?style=flat-square&logo=openjdk&logoColor=white)
![Vue 3](https://img.shields.io/badge/Vue-3.4-4FC08D?style=flat-square&logo=vue.js&logoColor=white)
![MySQL](https://img.shields.io/badge/MySQL-8.0-4479A1?style=flat-square&logo=mysql&logoColor=white)
![Redis](https://img.shields.io/badge/Redis-7-DC382D?style=flat-square&logo=redis&logoColor=white)
![RabbitMQ](https://img.shields.io/badge/RabbitMQ-3.12-FF6600?style=flat-square&logo=rabbitmq&logoColor=white)

---

## 一、项目背景与设计目标

围绕外卖点餐场景中**多角色状态实时同步、高并发库存一致性、推荐冷启动、竞价排名可解释性、计价分账口径统一及大模型服务连续性**等核心问题，本项目采用前后端分离与模块化架构，构建了一套结构清晰、可复用、可演示运行的四端外卖平台：

- **四端统一契约与 Apple 视觉体系**：用户端 H5（暖橙）、骑手端 H5（系统绿）、商户端 Web（暖橙 macOS 风格）、管理端 Web（系统蓝 macOS 风格），共用一套 REST + WebSocket 接口契约与 JWT 角色鉴权。
- **核心交易高可靠**：订单严格状态机流转、Redis + Lua 原子库存扣减与异常回补、订单幂等令牌（`client_token`）、RabbitMQ 延迟队列 + 定时扫描双保险超时自动取消、计价与分账费率下单快照落库。
- **智能推荐与营销闭环**：HOT / ItemCF / UserCF / Tag+Geo 四路召回与 CTR、竞价权重融合排序；支持关键词 CPC 竞价与「本周星选」周榜竞价，并配套**全链路店铺流量与转化分析面板**（曝光 → 进店渠道分布 → 加购 → 下单购买率 → 菜品购买率与竞价 ROI）。
- **原生 Java AI 引擎与工具闭环**：内置多模型池三级降级（免费池 / OpenAI 兼容 / 本地 Ollama + 冷却熔断），集成 `waimai-ai-tool` 12 个业务工具与动态卡片渲染、高危操作二次确认、推荐理由生成、评论异步情感分析与销量预测。

---

## 二、系统架构

```mermaid
flowchart TB
    subgraph Clients["前端展示层（Vue 3 + TypeScript Monorepo）"]
        U["用户端 H5 (:5173)<br/>Vant 4 · 点餐/推荐/AI客服/追踪"]
        R["骑手端 H5 (:5174)<br/>Vant 4 · 抢单/配送/定位/沟通"]
        M["商户端 Web (:5175)<br/>Element Plus · 经营/竞价/流量/售后"]
        A["管理端 Web (:5176)<br/>Element Plus · 大屏/审核/结算/AI模型池"]
    end

    subgraph Server["后端业务与智能服务层（Spring Boot 3）"]
        API["REST API & WebSocket 实时推送<br/>JWT 鉴权 · 角色隔离 · 限流"]
        BIZ["核心业务域<br/>订单状态机 · 模拟支付 · 计价分账 · 配送轨迹 · 流量归因"]
        REC["推荐与营销引擎<br/>四路召回 · 融合精排 · 竞价排名 · 竞价大厅"]
        AI["内置 Java AI 引擎 + waimai-ai-tool<br/>模型池三级降级 · Function Calling · 情感分析 · 销量预测"]
    end

    subgraph Infra["数据与基础设施层"]
        MYSQL[("MySQL 8.0<br/>核心业务与快照数据")]
        REDIS[("Redis 7<br/>Lua库存 · 画像/CF · 轨迹ZSet · 配额")]
        MQ[("RabbitMQ 3.12<br/>15分钟订单超时延迟队列")]
        AMAP["高德地图开放平台<br/>地图展示 · 定位与轨迹"]
    end

    Clients -->|HTTP / WebSocket| API
    API --> BIZ
    API --> REC
    API --> AI
    BIZ --> MYSQL
    BIZ --> REDIS
    BIZ --> MQ
    REC --> MYSQL
    REC --> REDIS
    AI --> MYSQL
    AI --> REDIS
    BIZ -.-> AMAP
```

> **架构演进说明**：开题初期曾规划由独立 Python（FastAPI）服务承担大模型封装与离线协同过滤；在工程深化阶段，为消除跨语言网络回环、简化一键部署并实现 AI 工具调用与用户 JWT 权限的进程内安全闭环，已将大模型网关、模型池降级、Function Calling 编排与 UserCF 批处理统一重构为**纯 Java 原生引擎**（`waimai-ai-tool` + `com.waimai.ai.engine`）。

---

## 三、八大功能模块一览

| 编号 | 功能模块（对照开题报告） | 核心实现内容 | 对应端 |
|---|---|---|---|
| 1 | **账号与权限模块** | 用户/商户/骑手/管理员注册登录、JWT 双令牌刷新、30 天免登录、IP 限流、`@RequireRole` / `@PublicApi` 鉴权、收货地址管理 | 四端 |
| 2 | **商家与菜品模块** | 商家入驻审核、店铺信息与配送范围维护、菜品分类与 CRUD、上下架、划线价折扣、库存管理 | 商户端 / 管理端 |
| 3 | **购物车与订单模块** | 购物车校验、距离动态计价预览、优惠券抵扣、`client_token` 幂等下单、模拟扫码收银台与回调支付、订单状态机、15 分钟超时自动取消 | 用户端 / 商户端 |
| 4 | **配送与定位模块** | 骑手抢单/取餐/送达、WebSocket 实时位置推送、Redis ZSet 轨迹缓存与 MySQL 冷热归档、模拟骑行、地图弹性分级（L1/L2/L3） | 骑手端 / 用户端 |
| 5 | **推荐与营销模块** | HOT / ItemCF / UserCF / Tag+Geo 四路召回、质量/CTR/竞价权重融合排序、冷启动口味偏好设置、领券大厅、关键词 CPC 竞价与「本周星选」竞价大厅 | 用户端 / 商户端 / 管理端 |
| 6 | **AI 智能服务模块** | 进程内 Function Calling 智能客服（12 业务工具 + 动态交互卡片 + 二次确认）、推荐理由生成、评论异步情感分析、销量预测、模型池动态管理与三级降级 | 用户端 / 商户端 / 管理端 |
| 7 | **评价与互动模块** | 订单评价与 DFA 敏感词过滤、商家回复、收藏夹、用户-商家-骑手三方实时 IM 会话、售后工单流转 | 用户端 / 商户端 / 骑手端 |
| 8 | **运营与结算模块** | 商户/骑手审核、评价治理、动态系统参数（`sys_config`）、平台/商家/骑手三方收入结算、经营数据大屏、推荐监控、**全链路店铺流量与转化分析面板** | 管理端 / 商户端 |

---

## 四、关键技术问题与解决方案

1. **订单状态机与库存一致性**
   - 订单通过严格状态机迁移（`PENDING_PAYMENT → PAID → ACCEPTED → WAITING_PICKUP → DELIVERING → DELIVERED` / `CANCELLED` / `REFUNDED`）。
   - 下单使用 **Redis + Lua 脚本**原子检查并扣减库存，落库异常自动回补；`client_token` 结合 Redis 占位锁与数据库唯一索引防止重复下单；超时取消采用 **RabbitMQ 延迟死信队列 + 定时任务每分钟兜底**双保险。
2. **推荐冷启动与融合排序**
   - 新用户通过首次口味偏好弹窗 + 地理范围 `GEO` 与 `TAG` 召回缓解冷启动；精排按可配置权重融合推荐分、质量分、实时 CTR 与商家竞价分，并通过管理端推荐监控页追踪曝光 → 点击 → 下单漏斗。
3. **竞价排名、流量归因与投流收益闭环**
   - 搜索与列表广告按 `eCPM = 出价 × 质量分` 排序并标注「广告」标识；同步落地 `shop_traffic_event` 埋点表，采集店外曝光、进店渠道（大厅/星选竞价/搜索/搜索广告/推荐/AI 助手）、加购与下单转化，在商户端与管理端直观展示**进店购买率、商品购买率与竞价 ROI**。
4. **计价与分账口径统一**
   - 配送费（起步费 + 超距里程计价 + 封顶）与平台/商家/骑手三方抽成统一经 `PricingService` 计算，并将距离、费率与三方分账金额以**快照字段**持久化在 `orders` 表中，后续修改系统参数不影响历史账单。
5. **AI 服务降级与业务连续性**
   - 模型配置存于 `ai_model` 表，支持在管理端动态启停、拖拽排序与连通性测试；调用失败自动进入冷却期并依次切换至备用模型、本地 Ollama 或内置降级话术，确保点餐主流程零阻塞。

---

## 五、目录结构

```text
waimai/
├─ pom.xml                       # Maven 多模块父工程（waimai-ai-tool + waimai-server）
├─ sql/                          # 数据库建表与初始化脚本
│  ├─ waimai.sql                 # 主业务建表与基础数据
│  ├─ bid_hall_init.sql          # 竞价大厅（hall_offer / hall_winner）
│  ├─ shop_traffic_init.sql      # 店铺流量与转化埋点表（shop_traffic_event）
│  ├─ ai_model_init.sql          # AI 模型池配置表
│  ├─ im_init.sql / pay_init.sql # 三方 IM、售后工单与模拟支付表
│  └─ demo_data.sql              # 演示数据脚本
├─ waimai-ai-tool/               # AI 业务工具框架（12 工具 + 卡片 DTO + 权限与审计）
├─ waimai-server/                # Spring Boot 3 后端（含内置 Java AI 引擎、启动表守卫、WebSocket）
├─ waimai-web/                   # Vue 3 前端 Monorepo (npm workspaces)
│  ├─ packages/shared/           # 四端共享：Axios 封装、JWT 刷新、WS 客户端、定位工具
│  └─ apps/
│     ├─ user-h5/                # 用户端 H5     http://localhost:5173
│     ├─ rider-h5/               # 骑手端 H5     http://localhost:5174
│     ├─ merchant-web/           # 商户端 Web    http://localhost:5175
│     └─ admin-web/              # 管理端 Web    http://localhost:5176
├─ docs/                         # 设计文档、测试用例、开题对照报告与 AI 工具文档
├─ docker-compose.yml            # 容器编排（MySQL / Redis / RabbitMQ / Server / Nginx）
└─ nginx.conf                    # 生产环境四端静态路由与反向代理配置
```

---

## 六、快速启动

### 环境要求

- **JDK 17+**（推荐 JDK 21）与 **Maven 3.9+**
- **Node.js 18+**（npm workspaces）
- **MySQL 8.0**（默认连接本机 `localhost:3306/waimai`）
- **Docker Desktop**（运行 Redis 7 与 RabbitMQ 3.12）

### 1. 初始化数据库

创建 `waimai` 数据库并导入主脚本（后端启动时 `SchemaInitializer` 会自动兜底创建 `hall_offer`、`hall_winner`、`shop_traffic_event` 等增量表，`DataInitializer` 会在空库时自动生成演示账号与默认配置）：

```bash
mysql -u root -p -e "CREATE DATABASE IF NOT EXISTS waimai DEFAULT CHARACTER SET utf8mb4;"
mysql -u root -p waimai < sql/waimai.sql
mysql -u root -p waimai < sql/ai_model_init.sql
mysql -u root -p waimai < sql/im_init.sql
mysql -u root -p waimai < sql/pay_init.sql
mysql -u root -p waimai < sql/bid_hall_init.sql
mysql -u root -p waimai < sql/shop_traffic_init.sql
mysql -u root -p waimai < sql/dish_favorite_init.sql
```

在项目根目录复制 `.env.example` 为 `.env`（已被 `.gitignore` 忽略，`application.yml` 启动时自动加载所有密钥）：

```dotenv
MYSQL_USERNAME=root
MYSQL_PASSWORD=你的MySQL密码
AMAP_JS_KEY=你的高德JS_API_Key
AMAP_SECURITY_CODE=你的高德安全密钥
AMAP_WEB_KEY=你的高德Web服务Key
DEEPSEEK_API_KEY=你的DeepSeek_API_Key（可选）
```

### 2. 开发模式一键启动（推荐）

首次运行前先安装前端依赖：

```bash
cd waimai-web && npm install
```

随后在 IDE 中直接运行 `WaimaiApplication`（或在根目录执行 Maven 启动）：

```bash
mvn -pl waimai-server spring-boot:run
```

后端启动后默认会自动完成以下动作（可通过 `application.yml` 中 `waimai.deps.auto-start` 与 `waimai.frontend.auto-start` 开关控制）：
1. 前置拉起 `docker compose` 中的 `redis` 与 `rabbitmq` 容器并等待服务就绪；
2. 校验增量表结构并按需初始化演示数据；
3. 自动拉起四端 Vite 开发服务器（端口 `5173 ~ 5176`），停止后端时同步回收容器与前端进程。

如需单独调试前端某一端：

```bash
cd waimai-web
npm run dev:user      # 用户端 http://localhost:5173
npm run dev:rider     # 骑手端 http://localhost:5174
npm run dev:merchant  # 商户端 http://localhost:5175
npm run dev:admin     # 管理端 http://localhost:5176
```

### 3. 生产模式 Docker 一键部署

```bash
# 1. 构建四端前端静态资源
cd waimai-web && npm install && npm run build && cd ..

# 2. 启动全套容器（生产配置自动关闭本地 dev 自动拉起钩子）
docker compose up -d --build
# 入口：http://localhost (用户端) | /rider | /merchant | /admin
```

---

## 七、演示账号与核心配置

### 默认演示账号（空库首次启动自动生成）

| 角色 | 账号 | 密码 | 访问地址 |
|---|---|---|---|
| 管理员 | `admin` | `admin123` | `http://localhost:5176` |
| 演示用户 | `13800000001` | `123456` | `http://localhost:5173` |
| 演示商户 | `13800000002` | `123456` | `http://localhost:5175` |
| 演示骑手 | `13800000003` | `123456` | `http://localhost:5174` |

### 大模型与高德地图配置

所有外部密钥均支持在管理端动态配置（存入 `sys_config` / `ai_model` 表，无需改代码重启）：
- **AI 模型池**：进入管理端「AI 模型」，可配置 OpenCode Zen 免费模型、DeepSeek / 通义千问等 OpenAI 兼容端点或本地 Ollama，并支持一键连通测试与优先级拖拽排序。
- **高德地图**：进入管理端「系统参数」，填写 `map.js_key` 与 `map.security_code`（高德开放平台 JS API 2.0 个人开发者免费额度即可）。
- **骑手端地图弹性分级**：通过 `waimai-web/apps/rider-h5/.env` 中的 `VITE_APP_MAP_LEVEL` 控制（`0` = 纯接单流转，`1` = 地图路线，`2` = 实时定位/模拟骑行，默认 `2`）。

---

## 八、测试与构建验证

```bash
# 运行后端全量单元测试（waimai-ai-tool + waimai-server）
mvn test -pl waimai-server -am

# 构建四端前端生产包
cd waimai-web
npm run build -w apps/user-h5
npm run build -w apps/rider-h5
npm run build -w apps/merchant-web
npm run build -w apps/admin-web
```

---

## 九、项目文档导航（`docs/`）

| 编号 | 文档 | 说明 |
|---|---|---|
| 01 | [完整设计文档](docs/01-完整设计文档.md) | 系统详细规格：数据库 DDL、接口契约、推荐与竞价算法、Prompt 设计 |
| 02 | [模拟支付模块设计](docs/02-模拟支付模块设计.md) | 网关回调驱动支付架构与幂等收银台设计 |
| 03 | [全链路测试用例](docs/03-全链路测试用例.md) | 多端功能用例清单与测试分层体系 |
| 04 | [开题对照检查报告](docs/04-开题对照检查报告_2026-11-30.md) | 阶段性代码与开题承诺逐条对照记录 |
| 05 | [工作计划](docs/05-工作计划.yaml) | 迭代计划与验收标准 |
| 06 | [前端设计](docs/06-前端设计.md) | 四端 Vue 3 Monorepo 工程说明 |
| 07 | [示例数据说明](docs/07-示例数据说明.md) | 演示数据初始化说明 |
| 08~10 | [AI 工具系统索引](docs/AI工具系统索引.md) | AI 可调用业务工具架构、实现与快速上手指南 |
| 11 | [系统测试与推荐对比实验报告](docs/11-系统测试与推荐对比实验报告.md) | 接口压测、WebSocket 延迟、并发防超卖、多路召回对比、销量预测回测与 AI 三级降级实测 |
