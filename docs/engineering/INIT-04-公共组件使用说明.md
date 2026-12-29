# INIT-04 公共组件使用说明

- 日期：2026-12-29
- 对应任务：S4-09（D4-09）
- 依赖范围：既有 `ruoyi-common-core`、`ruoyi-common-redis`，未新增 Maven 模块/锁定版本升级

## 1. 组件目录

| 组件 | 位置 | 使用方式 |
| --- | --- | --- |
| 统一 Trace | `com.ruoyi.common.core.infra.HotelTraceFilter` | Servlet Filter，优先复用 `X-Trace-Id`，否则生成；写入 MDC 与响应头并清理上下文；自动配置 `HotelTraceAutoConfiguration` |
| 敏感数据脱敏 | `com.ruoyi.common.core.infra.HotelSensitiveDataMasker` | 提供手机号、身份证、银行卡、邮箱等通用脱敏；日志/审计只允许输出脱敏后文本 |
| 中间件健康 | `com.ruoyi.common.core.infra.RocketMQHealthIndicator` + `HotelInfraHealthAutoConfiguration` | 在 actuator health 中输出 `rocketMQ` 组件；`hotel.health.rocketmq.enabled` 控制 |
| Redis Key/TTL | `ruoyi-common-redis` 的 `HotelRedisKeyFactory`/`HotelRedisProperties` | 统一前缀、租户/全局隔离、默认 TTL；见 Redis 规范 |
| MQ 幂等 | `com.ruoyi.common.redis.service.HotelMqIdempotency` | 消费者调用 `executeOnce(group, eventId, action)`；见 MQ 说明 |
| 通用 Outbox | `com.ruoyi.common.core.outbox.*` | 业务事务内插入 Outbox，发布器签名发送；见 MQ 说明 |
| 共享基础设施配置 | Nacos `application-dev.yml` + 各服务 bootstrap import | 统一管理端点、trace、health 等非敏感公共配置 |

## 2. 自动配置

- `HotelTraceAutoConfiguration`、`HotelInfraHealthAutoConfiguration`、`HotelOutboxAutoConfiguration` 已登记到 `ruoyi-common-core` 的 `AutoConfiguration.imports`；
- `HotelRedisKeyAutoConfiguration`、`HotelMqIdempotencyAutoConfiguration` 已登记到 `ruoyi-common-redis` 的 `AutoConfiguration.imports`；
- 公共 Outbox 的条件装配：仅在存在 `JdbcTemplate` 时创建仓库，仅在存在仓库时创建发布器；auth/gateway 等无数据源服务不会因缺少 `JdbcTemplate` 启动失败。

## 3. 兼容与测试

- 平台 `PlatformOutboxPublisher` 保留原 `platform_outbox` 表与定时任务，传输层复用 `HotelOutboxTransport`；平台 `PlatformAuthorizationEventHandler` 增加 `HotelMqIdempotency` 幂等调用。
- 新增测试：Trace 2、脱敏 2、RocketMQ Health 2、Outbox Publisher 3、Outbox Repository 3、Redis Key 3、MQ 幂等 3，共 18 个公共组件测试全部通过；平台处理器既有 2 个测试继续通过；全量套件 203 个通过（见测试报告）。

## 4. 限制

- Trace 过滤仅处理 Servlet 请求，Feign/MQ 透传依赖既有 INIT-03/04 事件字段，不改变现有接口契约；
- 公共 Outbox 不自动创建业务表，使用前需运行既有 DDL/迁移；
- 旧业务代码未强制全部切换到脱敏器/KeyFactory，只在新增公共组件与后续业务中强制使用。
