# INIT-04 MQ 与 Outbox 机制说明

- 日期：2026-12-29
- 对应任务：S4-07、S4-08（D4-07、D4-08）
- 运行环境：RocketMQ 5.3.1，topic `hotel-events`，nameserver `hotel-rocketmq-namesrv:9876`

## 1. 机制设计

- **事务 Outbox**：业务事务内写入 Outbox（平台 `platform_outbox`，通用 `ht_event_outbox`），状态 `PENDING`；`@Scheduled(fixedDelay=1000)` 发布器每批读取 50 条，签名后同步发送 RocketMQ，成功后置为 `SUCCESS`，失败按指数退避更新 `retry_count`/`next_retry_time`，事件不丢弃。
- **签名**：复用 INIT-03 `HotelEventSigner`（Ed25519 JWS），事件体包含 eventId/eventType/eventVersion/occurredAt/traceId/sourceService/data；消费端由 `HotelEventVerifier` 验签并校验来源。
- **幂等消费**：`HotelMqIdempotency.executeOnce(consumerGroup, eventId, action)` 使用 Redis `setIfAbsent` 锁 + `done` 标记；重复事件跳过并记录日志，业务失败释放锁并抛出异常以触发 RocketMQ 重试。消费者组为 `hotel-platform-consumer`。
- **重试/死信**：发布器最大重试 10 次，超过后保持 PENDING 并将下次重试推迟 24 小时并告警日志；RocketMQ 消费侧依赖 broker 重试队列与 DLQ。生产消费失败排查需查看 RocketMQ 控制台/日志中的 `%DLQ%<consumerGroup>` 队列。
- **公共抽象**：`ruoyi-common-core` 提供 `HotelOutboxEvent`、`HotelOutboxRepository`、`HotelOutboxPublisher`、`HotelOutboxTransport`（解耦 RocketMQ 客户端）、`HotelOutboxProperties`、`HotelOutboxAutoConfiguration`；平台已有 `PlatformOutboxPublisher` 适配相同传输接口并保留原有表结构。

## 2. 配置项

```yaml
hotel:
  outbox:
    enabled: true
    topic: hotel-events
    source-service: hotel-platform
    batch-size: 50
    max-retries: 10
```

默认值同上；`hotel.outbox.enabled=false` 或缺少数据源/JDBC 模板时公共 Outbox 自动配置不创建仓库与发布器，避免影响 auth/gateway 等无数据源服务。

## 3. 测试与验证

- `HotelOutboxPublisherTest` 3 个：签名发送并标记成功、发送失败退避且不丢事件、缺少 transport 保持 PENDING；
- `HotelOutboxRepositoryTest` 3 个：在 H2 上验证插入/读取 PENDING/标记成功/重试字段更新；
- `HotelMqIdempotencyTest` 3 个：重复跳过、业务异常释放锁、并发占用拒绝；
- 运行验证：`hotel-platform` 重启后健康 `rocketMQ=UP`；平台 Outbox 既有 T3-05 证据仍有效；本次全量 203 tests 全部通过，测试日志 `evidence/INIT-04/evidence/s4-11-full-clean-package.log`。

## 4. 已知限制

- 失败后保持 PENDING 并等待下轮/延后重试，不自动删除事件；超过 10 次仅有日志退避，不自动写死信表（不修改既定表结构/状态枚举），需运维按 RocketMQ DLQ 与日志处置。
- 消费幂等标记 TTL 默认 24 小时，业务必须保留可重放窗口；需要更长幂等期时调整 `hotel.redis.mq-idempotency-ttl`。
- 6 个骨架服务目前无业务 Event Handler，通用监听器与幂等机制通过公共组件单测验证，待出现真实业务入口后补业务回归（沿用已验收的 T3-06 口径）。
