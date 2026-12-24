# 校园皮肤健康管理平台 · 后端（毕业设计）

面向校园皮肤健康服务的软硬件一体系统后端：Java + Spring Boot 单体应用，配套一个 Python 皮肤检测 AI 服务，覆盖「检测 → 建议 → 推荐 → 下单 → 预约 → 售后」完整业务闭环。

> 说明：这是本科毕业设计（2027 届），用于展示工程能力，**不是生产系统**。支付走沙箱环境，数据为测试数据，仓库内不含任何真实密钥与证书。

---

## 技术栈

| 层 | 技术 |
|---|---|
| 后端 | Java 8、Spring Boot 2.5.5、MyBatis-Plus、Spring MVC |
| 数据库 | MySQL 8（61 张表）、Redis（缓存）、RabbitMQ（异步/死信） |
| 安全 | RBAC 菜单级 + 接口级权限、短信/邮箱验证码登录、操作日志 |
| 支付 | 微信支付 API v3（证书验签 + AES-GCM 解密）、支付宝 RSA2 回调验签（**沙箱环境**） |
| 运维 | Docker Compose、Nginx HTTPS、Prometheus + Grafana + Loki、Actuator |
| AI 服务 | Python + Flask + OpenCV（YuNet 人脸检测 + 肤质特征分析，默认端口 5001） |
| 智能体 | AgentServiceImpl：工具型智能体，14 个受控工具（环境/设备/订单/预约/售后/会员/知识） |
| 测试 | 30 项全系统冒烟、6 项安全检查、支付沙箱全流程脚本 |

---

## 目录结构

```text
campus-skin-backend/
├── server/                       # Spring Boot 后端
│   ├── pom.xml
│   └── src/main/
│       ├── java/com/gk/study/
│       │   ├── controller/       # 44 个 Controller，104 个映射接口（50 GET + 54 POST）
│       │   ├── service/          # 业务服务（含 AgentServiceImpl）
│       │   ├── payment/          # 微信支付 v3 / 支付宝实现、验签解密工具
│       │   ├── permission/       # RBAC 权限
│       │   ├── config/ interceptor/ handler/ utils/
│       │   └── ...
│       └── resources/
│           ├── application.properties        # 已脱敏：口令走环境变量
│           ├── mapper/                       # MyBatis XML
│           └── schema.sql                    # 核心 41 张表（启动自动建表）
├── ai-service/                   # Python 皮肤检测服务（Flask，默认 127.0.0.1:5001）
│   └── analyzer.py / app.py / models/face_detection_yunet_2023mar.onnx
├── db/
│   └── schema.sql                # 当前库 61 张表完整结构（仅 DDL，无数据）
└── .gitignore / LICENSE
```

---

## 规模与统计口径

| 项 | 数值 | 统计口径 |
|---|---|---|
| 数据表 | **61 张** | `db/schema.sql`（本地库 2026-12 导出）；`server/.../schema.sql` 为早期核心 41 张 |
| REST 接口 | **104 个** | `@GetMapping` 50 + `@PostMapping` 54（44 个 Controller，不含类级 `@RequestMapping`） |
| 业务模块 | 7 个 | 交易、供应链、会员、财务、预约、权限、AI/设备 |
| 角色 | 3 类前台 + 8 类后台 | 见 `permission/` 与角色表 |
| 智能体工具 | 14 个 | `AgentServiceImpl.toolNames()` |
| 冒烟 / 安全检查 | 30 / 6 项 | 本地 `full-system-smoke`、`security-smoke` 报告（脚本未随仓库发布） |

---

## 快速开始（本地）

前置：JDK 8、Maven 3.8+、MySQL 8、Redis、RabbitMQ。

```bash
# 1. 建库并导入结构
mysql -uroot -p -e "CREATE DATABASE Makeup DEFAULT CHARACTER SET utf8mb4;"
mysql -uroot -p Makeup < db/schema.sql

# 2. 通过环境变量注入口令（不要把口令写回配置文件）
export DB_PASSWORD=your_mysql_password
export RABBITMQ_PASSWORD=guest
export CORS_ALLOWED_ORIGIN_PATTERNS='http://localhost:[*]'

# 3. 启动
cd server
mvn spring-boot:run          # 默认 http://127.0.0.1:9100/api
```

可选环境变量（节选）：`REDIS_HOST`、`RABBITMQ_HOST`、`MAIL_HOST/MAIL_USERNAME/MAIL_PASSWORD`、`PAYMENT_SANDBOX_ENABLED`（默认 `true`）、`WECHAT_PAY_*`、`ALIPAY_*`、`AGENT_LLM_BASE_URL / AGENT_LLM_API_KEY / AGENT_LLM_MODEL`、`DEVICE_BOOTSTRAP_SECRET`。

AI 服务：

```bash
cd ai-service
pip install -r requirements.txt
python app.py
```

---

## 智能体（Agent）模块

- `AgentServiceImpl` 内置**本地工具型智能体**：Router 按关键词/页面路由到订单、预约、会员、环境、肤质、售后等处理分支；未配置大模型时也可运行。
- 配置 `AGENT_LLM_*`（OpenAI 兼容接口）后自动接入大模型；调用失败/超时时回退本地编排。
- **14 个受控工具**：`environment.snapshot`、`world_model.predict`、`world_model.plan`、`device.propose_action`、`device.confirm_action`、`orders.recent`、`orders.cancel`、`appointments.recent`、`appointments.cancel`、`aftersale.recent`、`aftersale.propose`、`membership.info`、`membership.checkin`、`knowledge.skin`。
- 写操作（设备动作等）采用**提案 → 确认**两阶段；确认时校验身份、资源归属、状态与时效。

---

## 安全与验证（已做的）

- **RBAC**：菜单级 + 接口级权限；匿名访问管理端接口被拒绝。
- **支付安全**：微信 v3 平台证书验签 + AES-GCM 解密；支付宝 RSA2 回调验签；验签失败不推进订单。**默认沙箱模式**（`payment.sandbox.enabled=true`），未配置真实商户证书。
- **冒烟**：30 项全系统检查（登录/管理员鉴权/移动端/商品/推荐/预测/分群/仓库/采购/批次库存/订单/评论/设备与 Agent 概览等）。
- **安全检查**：6 项（前端健康、匿名管理拒绝、CORS 来源校验、Actuator 未暴露、SQL 注入冒烟、后端健康）。
- **压测（本地单机）**：10 并发 / 220 请求 / 0 错误（报告见本地，未随仓库）。

---

## 诚实边界

- 本科毕业设计，个人项目；前端（Vue 3 管理后台/移动端）与小程序外壳未包含在本仓库。
- 支付仅沙箱联调通过，**没有真实商户号与真实资金流**。
- 智能体评测为 12 条合成用例（流程验证），不代表线上泛化效果；LLM 为可插拔配置，非强制依赖。
- 配置文件中不含真实口令；默认值仅用于本地演示，部署前请全部改为环境变量。

## License

MIT © 2026 张智鹏
