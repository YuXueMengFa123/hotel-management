# INIT-04 Redis 使用规范

- 日期：2026-12-29
- 对应任务：S4-05（D4-05）
- 代码位置：`backend/ruoyi-common/ruoyi-common-redis`

## 1. 公共组件

| 组件 | 作用 |
| --- | --- |
| `HotelRedisProperties` | 统一配置前缀与默认 TTL：`hotel.redis.key-prefix`（默认 `hotel`）、`hotel.redis.default-ttl`（默认 1 小时）、`hotel.redis.mq-idempotency-ttl`（默认 24 小时） |
| `HotelRedisKeyFactory` | 统一构造 `{prefix}:tenant:{tenantId}:{namespace}:{...}` 与 `{prefix}:global:{namespace}:{...}`；拒绝空/非正租户、非法字符和空段；对可能包含分隔符的 MQ 标识使用哈希段 |
| `HotelMqIdempotency` | MQ 消费幂等辅助：`executeOnce(group, eventId, action)`；成功后写入 `done` 键，重复消息跳过；业务失败/并发占用抛出异常并释放锁 |

默认前缀与 TTL 可通过 Nacos 环境变量覆盖，旧业务缓存键不在本阶段强制迁移，保持兼容。

## 2. 约束与测试

- 租户键必须显式带租户 ID，不能用一个全局键混存多租户数据；跨租户访问由上层上下文校验。
- 幂等键为全局命名空间（哈希后），避免租户间冲突；TTL 默认 24 小时，可按消息重放窗口调整。
- 单元测试：`HotelRedisKeyFactoryTest` 3 个（租户/全局键隔离、非法输入拒绝、哈希确定性）；`HotelMqIdempotencyTest` 3 个（重复跳过、业务异常释放锁、并发占用拒绝）。
- 回归相关：`TenantAuthzVersionServiceTest` 3 个继续通过；全量测试结果见 `s4-12-regression-smoke.txt` 与测试报告。

## 3. 使用示例

```java
String key = keyFactory.tenantKey(tenantId, "scope", "user");
idempotency.executeOnce("hotel-platform-consumer", eventId, () -> handle(event));
```

## 4. 已知限制

- Redis 不可用时的降级策略由各业务调用方决定；认证版本键沿用 INIT-03 “缺失即拒绝”策略，不因本阶段改变。
- 基于 Redis 的分布式锁具有 TTL 自动过期语义，不能替代数据库事务一致性；Outbox 与幂等消费者共同提供最终一致保障。
