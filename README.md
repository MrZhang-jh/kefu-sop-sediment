# kefu-sop-sediment

SOP 历史数据沉淀服务，采用 Vue 3 + Spring Boot 3.3.4 前后端分离架构，后端使用 Java 17。

## 启动

```bash
./mvnw -s /Users/zhangjiahao02/home/maven/settings.xml \
  -Dmaven.repo.local=/Users/zhangjiahao02/home/maven/repository \
  spring-boot:run
```

后端默认监听 `http://localhost:8080`，数据库使用 PostgreSQL。默认连接
`jdbc:postgresql://localhost:5432/kefu_sop`，可通过 `DB_URL`、`DB_USERNAME`、`DB_PASSWORD` 覆盖。
首次启动由 Flyway 执行 `db/migration` 下的 PostgreSQL 建表脚本，Hibernate 只校验表结构。

## 启动前端

```bash
cd frontend
npm install
npm run dev
```

访问 `http://localhost:5173/` 查看 Vue 数据质量看板。开发环境由 Vite 将 `/api` 转发到 Spring Boot；生产环境建议由网关统一暴露前端和 `/api`。

## 主要接口

- `POST /api/v1/ingestion/udesk/sessions`
- `POST /api/v1/ingestion/udesk/sub-session-details`
- `POST /api/v1/ingestion/udesk/tickets`
- `POST /api/v1/ingestion/feishu/reports`
- `GET /api/v1/batches/{batchId}`
- `GET /api/v1/metrics/overview`
- `GET /api/v1/metrics/trend`
- `GET /api/v1/metrics/invalid-reasons`
- `GET /api/v1/quality/records`
- `GET|POST /api/v1/categories`
- `GET /api/v1/tickets`
- `GET /api/v1/questions`
- `POST /api/v1/questions/classify`

所有写入接口必须携带 `Idempotency-Key` 请求头。

工单接口直接接收 Udesk 分页响应：`contents` 为工单列表，`size`、`total`、`total_pages` 会记录到接入批次。

会话接口直接接收 Udesk 会话列表响应：`item` 为会话列表，`size`、`total`、`total_pages` 同样记录到接入批次。列表中的扩展对象、工单 ID、挂起记录及完整原文使用 PostgreSQL `jsonb` 保存。每个 `ticket_ids[]` 元素还会写入 `session_ticket_link`，通过 `udesk_ticket_id` 与 `raw_ticket.udesk_ticket_id` 关联；即使工单数据稍后才同步，关联键也不会丢失。

`/v2/im/im_sub_session` 的原始响应写入 `sub-session-details` 接口：`im_sub_session_log` 补充会话摘要，`im_log_infos` 按消息 ID 幂等落入 `raw_message`。消息 JSON 原文保存在 `content_payload`，同时提取 `type` 和 `data.content` 供清洗、聚类与问答对生成使用；`info`、`image`、`video`、`close`、`lock`、`survey` 等非文本问答事件保留原文，但标记为噪声数据。

## Udesk 出站限流

所有 Udesk 工单和会话拉取统一通过 `UdeskApiClient`。默认每个接口单实例限制为 `1 QPS`、最大并发 `1`、最大等待 `5s`，连接超时 `2s`、读取超时 `5s`。

调用 Udesk 前会按 Query 参数原始顺序生成签名并将 `sign` 追加在最后。密钥仅通过环境变量 `UDESK_SECRET` 注入，不要提交到配置文件或源码。

可通过环境变量调整：`UDESK_TICKET_QPS`、`UDESK_SESSION_QPS`、`UDESK_TICKET_MAX_CONCURRENT`、`UDESK_SESSION_MAX_CONCURRENT`。多实例部署时，这些值是单实例限额，总 QPS 约等于单实例 QPS × 实例数，应按线上允许总量拆分配置。

## 会话写入示例

```bash
curl -H 'Content-Type: application/json' \
  -H 'Idempotency-Key: session-20260814-001' \
  -d '{
    "status": 0,
    "size": 1,
    "total": 1,
    "total_pages": 1,
    "item": [{
      "session_id": 4648067524,
      "sub_session_id": 4764472964,
      "customer_id": 5625864724,
      "agent_id": 1609854,
      "created_at": "2026-08-11 09:06:21",
      "ticket_num": 1,
      "ticket_ids": [1364489034]
    }]
  }' \
  http://localhost:8080/api/v1/ingestion/udesk/sessions
```

## 问题语义分类与问答生成

数据库需要安装 `pgvector` 扩展，Flyway `V2` 会创建 1536 维 HNSW 向量索引。启动前配置 OpenAI 兼容模型服务：

```bash
export AI_ENABLED=true
export AI_API_KEY=your-api-key
export AI_BASE_URL=https://api.openai.com
export AI_CHAT_MODEL=gpt-4.1-mini
export AI_EMBEDDING_MODEL=text-embedding-3-small
```

向量模型必须输出 1536 维。系统从尚未分类且已有消息详情的会话中提取核心问题，通过余弦相似度匹配已有问题簇；默认相似度达到 `0.85` 归入已有簇，否则创建问题簇，并根据代表性原始会话生成标准问题和答案。LLM 无法从会话确认答案时会标记“需人工补充”，不会虚构答案。
