# INIT-04 Redis 使用规范

- 日期：2026-12-29（2026-12-30 评审复查整改更新）
- 对应任务：S4-05（D4-05）
- 代码位置：`backend/ruoyi-common/ruoyi-common-redis`

## 1. 公共组件

| 组件 | 作用 |
| --- | --- |
| `HotelRedisProperties` | 统一配置前缀与默认 TTL：`hotel.redis.key-prefix`（默认 `hotel`）、`hotel.redis.default-ttl`（默认 1 小时）、`hotel.redis.mq-idempotency-ttl`（默认 24 小时） |
| `HotelRedisKeyFactory` | 统一构造 `{prefix}:tenant:{tenantId}:{namespace}:{...}` 与 `{prefix}:global:{namespace}:{...}`；拒绝空/非正租户、非法字符和空段；对可能包含分隔符的 MQ 标识使用哈希段 |
| `HotelMqIdempotency` | MQ 消费幂等辅助：`executeOnce(group, eventId, action)`；随机 token 短锁（默认 60s）+ 后台 20s Lua compare-pexpire 续租、锁内复查 done、成功后写入 `done` 键（默认 24h）、Lua compare-delete 解锁；重复的已完成消息跳过，并发占用或业务失败抛异常以触发重试；Redis 访问异常 fail-closed，不执行本地动作 |

默认前缀与 TTL 可通过 Nacos 环境变量覆盖，旧业务缓存键不在本阶段强制迁移，保持兼容。

## 2. 约束与测试

- 租户键必须显式带租户 ID，不能用一个全局键混存多租户数据；跨租户访问由上层上下文校验。
- 幂等键为全局命名空间（哈希后），避免租户间冲突；TTL 默认 24 小时，可按消息重放窗口调整。
- 单元测试：`HotelRedisKeyFactoryTest` 3 个（租户/全局键隔离、非法输入拒绝、哈希确定性）；`HotelMqIdempotencyTest` 6 个（重复跳过、业务异常释放锁后重试、并发占用拒绝、Lua token 解锁、续租保留 owner、Redis 不可用 fail-closed）。
- 真实 Redis 集成测试：`HotelRedisIntegrationTest` 7 个，默认仅 `HOTEL_REDIS_INTEGRATION=true` 时启用，连接本地 Compose Redis `127.0.0.1:16379`，覆盖 UTF-8 租户 key 隔离与 TTL、并发重复只执行一次并写 done、短租约续租、业务失败释放重试、错误 owner 不能解锁、端点不可用不执行动作、端点恢复(端口转发恢复)后同一幂等实例只执行一次。
- `HotelRedisIntegrationTest` 测试证据见 `evidence/INIT-04/s4-08-outbox-and-redis-tests.txt` 与 `s4-11-full-clean-package.log`；回归相关 `TenantAuthzVersionServiceTest` 3 个继续通过。

## 3. 使用示例

```java
String key = keyFactory.tenantKey(tenantId, "scope", "user");
idempotency.executeOnce("hotel-platform-consumer", eventId, () -> handle(event));
```

## 4. 已知限制

- Redis 不可用时的降级策略由各业务调用方决定；认证版本键沿用 INIT-03“缺失即拒绝”策略；MQ 幂等组件在 Redis 不可用时直接抛异常，不执行 action（fail-closed）。
- 业务动作成功但写 done 标记前失败时，重试可能再次执行 action；业务副作用必须自身幂等或与业务幂等表配合。
- 基于 Redis 的分布式锁具有 TTL 自动过期语义，不能替代数据库事务一致性；Outbox 与幂等消费者共同提供最终一致保障。
- 普通 CI 未运行本地 Redis，真实 Redis 集成测试需显式设置 `HOTEL_REDIS_INTEGRATION=true`（或提供等价真实 Redis）后执行，不能把跳过当作通过。
