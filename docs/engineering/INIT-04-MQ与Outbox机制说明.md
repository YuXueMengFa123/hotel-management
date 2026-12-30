# INIT-04 MQ 与 Outbox 机制说明

- 日期：2026-12-29（2026-12-30 独立评审批次复查整改更新）
- 对应任务：S4-07、S4-08（D4-07、D4-08）
- 运行环境：RocketMQ 5.3.1，topic `hotel-events`，nameserver `hotel-rocketmq-namesrv:9876`

## 1. 机制设计

- **事务 Outbox**：业务事务内向本服务 schema 的 `ht_event_outbox` 插入 `PENDING` 事件；公共发布器 `HotelOutboxPublisher` 按 `hotel.outbox.publish-interval-ms`（默认 1000ms）定时认领到期批次（默认 50 条），签名后发送 RocketMQ，成功后置为 `SUCCESS`。失败按指数退避更新 `retry_count`/`next_retry_time`；达到 `hotel.outbox.max-retries`（默认 10）后置为 `FAILED`，不再被自动领取，等待运维查询后人工重放。
- **多实例认领与重复风险**：`claimPending` 在事务内以 `SELECT ... FOR UPDATE SKIP LOCKED`（H2 用 `FOR UPDATE`）锁定候选行，把 `next_retry_time` 改为 300 秒认领租约到期时间；成功/重试/失败更新都要求 `publish_status='PENDING' AND next_retry_time=<认领时的租约值>`，租约丢失时不覆盖其他实例结果。发布本身仍为至少一次语义：租约到期或发送成功后标记失败可能造成重复投递，业务消费必须幂等。
- **签名与消费**：复用 INIT-03 `HotelEventSigner`（Ed25519 JWS），事件体包含 eventId/eventType/eventVersion/occurredAt/traceId/sourceService/data；消费端由 `HotelEventVerifier` 验签并校验来源。
- **幂等消费**：`HotelMqIdempotency.executeOnce(consumerGroup, eventId, action)` 使用带随机 token 的 `setIfAbsent` 短租约锁（默认 60s，每 20s 用 Lua compare-pexpire 续租）；拿锁后再次检查 `done` 标记；成功后写入 done 标记（默认 TTL 24h）。重复的已完成消息直接跳过；并发占用或业务失败释放锁（Lua compare-delete）并抛异常，由 RocketMQ 重试。Redis 访问异常向上抛出即 fail-closed，不执行本地 action。
- **平台接入**：平台 `PlatformOutboxRepository` 已委托公共 `HotelOutboxRepository`，`PlatformOutboxPublisher` 与旧 `PlatformOutboxEvent` 已移除，避免旧实现与公共发布器并存导致双发；平台级 `PlatformAuthorizationEventHandler` 使用公共 `HotelMqIdempotency`，幂等组件缺失时运行时直接抛出异常（fail-closed）而非跳过幂等。平台通过 `PlatformRocketMqOutboxTransport` 实现 `HotelOutboxTransport`，`hotel-platform-dev.yml` 已开启 `publisher-enabled`。其余 8 个酒店服务当前不启用发布器、无业务消费者，公共 Outbox 以自动配置与机制级测试验证，业务入口出现后补齐发送/消费验证（沿用 m09147 的 T3-06 口径）。
- **公共抽象**：`ruoyi-common-core` 提供 `HotelOutboxEvent`、`HotelOutboxRepository`、`HotelOutboxPublisher`、`HotelOutboxTransport`、`HotelOutboxProperties`、`HotelOutboxAutoConfiguration`（`@AutoConfigureAfter(DataSourceAutoConfiguration, JdbcTemplateAutoConfiguration, DataSourceTransactionManagerAutoConfiguration)`）。仓储仅在 `JdbcTemplate` 存在时创建；发布器仅在 `publisher-enabled=true` 且仓储存在时创建，缺少 signer/transport 时保留 PENDING 并告警。
- **失败事件人工处置**：`GET /internal/outbox/failed` 查询 FAILED 事件，`POST /internal/outbox/{id}/replay` 将指定 FAILED 事件重置为 PENDING（`retry_count=0`，立即到期）；两个端点仅允许 `aud=hotel-platform` 的 SERVICE 身份调用。重放后由公共发布器重新发送、消费端验签和幂等处理。

## 2. 配置项

```yaml
hotel:
  outbox:
    repository-enabled: true
    publisher-enabled: true      # 默认 false，仅已接入签名的服务和传输实现时开启
    topic: hotel-events
    batch-size: 50
    max-retries: 10
    publish-interval-ms: 1000
```

事件 `sourceService` 默认取 `spring.application.name`。时间比较按 `datetime(3)` 毫秒精度归一，避免纳秒截断导致租约条件失效。

## 3. 测试与验证

- `HotelOutboxAutoConfigurationTest` 3 个：仓储在 JdbcTemplate 后正常装配；发布器仅按配置且依赖满足时创建；无 DataSource 的环境不报错。
- `HotelOutboxPublisherTest` 4 个：签名发送成功；失败重试退避；缺少 transport 保留 PENDING（配置 signer 缺失同理）；达到最大重试标记 FAILED。
- `HotelOutboxRepositoryTest` 6 个：H2 上插入/读取/认领/成功/重试、FAILED 查询与重放，以及 4 线程并发认领 30 行不重复。
- `HotelMqIdempotencyTest` 6 个：重复跳过、失败释放重试、占用拒绝、Lua token 解锁、续租保留 owner、Redis 不可用 fail-closed。
- `HotelRedisIntegrationTest` 7 个真实 Redis 用例：UTF-8 租户 key 隔离与 TTL、并发重复只执行一次并写 done、短租约续租、业务失败释放重试、错误 owner 不能解锁、端点不可用不执行 action、端点恢复后只执行一次。
- 平台：`InternalOutboxControllerTest` 2 个、`PlatformAuthorizationEventHandlerTest` 3 个；`hotel-platform` 共 29 tests 通过。
- 运行验证（2026-12-30，证据 `evidence/INIT-04/s4-08-outbox-runtime-failure-replay.txt`）：公共发布器在平台真实发送 T3-05 角色撤销/授予事件并被消费验签；停止 broker 注入故障后事件重试到 `FAILED`，`GET /internal/outbox/failed` 返回 1，人工 replay 后恢复 `SUCCESS` 并消费验签成功。
- 全量：`HOTEL_REDIS_INTEGRATION=true mvn -B -f backend/pom.xml clean package` 235 tests 全部通过（32 模块，0 failures/errors/skipped），日志 `evidence/INIT-04/evidence/s4-11-full-clean-package.log`，汇总 `s4-11-test-summary.txt`。

## 4. 已知限制

- `FAILED` 事件没有自动告警推送/自动重放，依赖运维通过内部接口查询并触发 replay；重放后的审计与监控需后续阶段完善。
- 消费幂等 done 标记 TTL 默认 24 小时，业务必须保留可重放窗口；需要更长幂等期时调整 `hotel.redis.mq-idempotency-ttl`。业务动作已成功但写 done 标记前失败时仍可能重复执行，业务副作用必须自身幂等/与业务幂等表配合。
- 6 个骨架服务与 merchant、ops 暂无业务消费者，未启用发布器；T3-06 业务入口出现后另补发送/消费与 DLQ 证据。
- RocketMQ 消费侧 broker 重试队列/DLQ 仍由 RocketMQ 负责；本阶段新增的是发布侧 `FAILED` 持久状态与人工重放接口。
