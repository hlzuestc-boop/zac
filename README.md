# demo-ai-location

基于 **Spring Boot 4 + Spring AI 2.1 + Ollama** 的 AI 对话演示工程，支持**流式对话**和**按会话隔离的多轮记忆**。

## 技术栈

| 组件 | 版本 / 说明 |
| --- | --- |
| Java | 17 |
| Spring Boot | 4.2.0 |
| Spring AI | 2.1.0 |
| 大模型 | Ollama `qwen2.5-coder:7b`（可配置） |
| 会话记忆 | `spring-ai-session` / `spring-ai-session-advisor` / `spring-ai-autoconfigure-model-session` |
| 构建工具 | Maven（含 Maven Wrapper） |
| 其他 | Lombok、Spring Web MVC、MySQL Connector/J（预留） |

## 功能特性

- **流式对话**：`POST/GET /ai/chat` 以流式文本返回模型输出。
- **会话记忆**：同一 `sessionId` 的多次请求共享上下文；未传 `sessionId` 时自动创建新会话，并在响应头 `X-Session-Id` 中返回。
- **会话隔离**：不同 `sessionId` 之间互不共享历史消息。
- **历史窗口**：每次请求最多带入最近 20 条消息（`MAX_HISTORY_MESSAGES`），并按完整对话轮次对齐，避免截断工具调用。
- **会话管理**：可查询指定会话当前生效的历史消息，也可删除会话以清除全部记忆。
- **会话有效期**：默认 TTL 为 `7d`（`spring.ai.session.time-to-live`）。
- **默认人设**：系统提示词为“你是可爱的助手，名字叫小团团”。
- **跨域支持**：允许跨域访问并暴露 `X-Session-Id` 响应头。

## 项目结构

```text
demo-ai-location
├── pom.xml
├── mvnw / mvnw.cmd
├── src
│   ├── main
│   │   ├── java/com/example/demoailocation
│   │   │   ├── DemoAiLocationApplication.java      # 启动类
│   │   │   ├── config
│   │   │   │   ├── CommonConfiguration.java        # ChatClient、会话存储、记忆顾问配置
│   │   │   │   └── MvcConfiguration.java           # CORS 配置
│   │   │   └── controller
│   │   │       └── ChatController.java             # 对话与会话管理接口
│   │   └── resources
│   │       └── application.yaml                    # Ollama 与会话配置
│   └── test
│       └── java/com/example/demoailocation
│           ├── DemoAiLocationApplicationTests.java # 上下文加载测试
│           └── SessionMemoryTests.java             # 会话记忆测试
└── README.md
```

## 会话记忆实现说明

- `CommonConfiguration` 中注册了 `SessionRepository`（默认 `InMemorySessionRepository`）和 `ChatClient`。
- `ChatClient` 默认挂载：
  - `SimpleLoggerAdvisor`：记录请求/响应日志；
  - `SessionAdvisors`：由 `SessionTurnAdvisor` 与 `SessionMemoryAdvisor` 组成，负责会话查找/创建、历史消息注入、消息落库和轮次管理。
- 记忆读取过滤器为 `EventFilter.active().toBuilder().lastN(20).build()`。
- 当前使用**内存会话存储**，应用重启后会话记忆会丢失。如需持久化，可替换为 `JdbcSessionRepository`（对应 `spring-ai-session-jdbc`）。

## 快速开始

### 1. 环境准备

- JDK 17+
- 本地启动 Ollama，并拉取模型：

```bash
ollama pull qwen2.5-coder:7b
```

### 2. 修改配置（如需要）

编辑 `src/main/resources/application.yaml`：

```yaml
spring:
  application:
    name: demo-ai-location
  ai:
    ollama:
      base-url: http://localhost:11434
      chat:
        model: qwen2.5-coder:7b
    session:
      time-to-live: 7d
```

### 3. 启动应用

```bash
# Windows
mvnw.cmd spring-boot:run

# macOS / Linux
./mvnw spring-boot:run
```

默认服务地址：`http://localhost:8080`

## 接口说明

### 1. 流式对话

```http
POST /ai/chat?prompt=你好&sessionId=可选会话ID
```

| 参数 | 位置 | 必填 | 说明 |
| --- | --- | --- | --- |
| `prompt` | query | 是 | 用户输入内容 |
| `sessionId` | query | 否 | 会话 ID；不传则新建会话 |

响应类型：`text/html;charset=utf-8`（流式文本）。

响应头：`X-Session-Id`，返回本次实际使用的会话 ID。后续请求携带该值即可延续同一会话记忆。

示例：

```bash
# 第一轮
curl -N "http://localhost:8080/ai/chat?sessionId=demo-1&prompt=%E6%9C%8912%E4%B8%AA%E8%8B%B9%E6%9E%9C%EF%BC%8C%E5%88%86%E7%BB%993%E4%B8%AA%E4%BA%BA%EF%BC%8C%E6%AF%8F%E4%BA%BA%E5%88%86%E5%87%A0%E4%B8%AA%EF%BC%9F"

# 第二轮（携带同一 sessionId）
curl -N "http://localhost:8080/ai/chat?sessionId=demo-1&prompt=%E5%A6%82%E6%9E%9C%E6%98%AF4%E4%B8%AA%E4%BA%BA%EF%BC%8C%E6%AF%8F%E4%BA%BA%E5%88%86%E5%87%A0%E4%B8%AA%EF%BC%9F"

# 不传 sessionId，从响应头获取新会话 ID
curl -iN "http://localhost:8080/ai/chat?prompt=hello"
```

### 2. 查询会话历史消息

```http
GET /ai/sessions/{sessionId}/messages
```

返回该会话当前生效的消息列表；会话不存在时返回 `404`。

响应示例：

```json
[
  { "role": "user", "content": "有12个苹果，分给3个人，每人分几个？" },
  { "role": "assistant", "content": "每个小朋友可以分到4个苹果。" },
  { "role": "user", "content": "如果是4个人，每人分几个？" },
  { "role": "assistant", "content": "如果这12个苹果要分给4个人，那么每个人可以得到3个苹果。" }
]
```

### 3. 删除会话

```http
DELETE /ai/sessions/{sessionId}
```

删除该会话及其全部记忆；成功返回 `204`，会话不存在时返回 `404`。

## 测试

```bash
# Windows
mvnw.cmd test

# macOS / Linux
./mvnw test
```

当前测试覆盖：

- Spring 应用上下文加载
- 同一会话记住历史消息
- 不同会话之间记忆隔离
- 删除会话后记忆被清除

## 注意事项

- 请确保 Ollama 已启动且已拉取配置的模型，否则对话请求会失败。
- 当前会话存储在内存中，重启应用后会话丢失；生产环境建议接入持久化 `SessionRepository`。
- 工程已包含 MySQL 驱动依赖，但默认未配置数据源。
- 同名前端演示工程位于 `D:\projects\chat-app`（React + Vite），默认代理 `/ai` 到 `http://localhost:8080`。
