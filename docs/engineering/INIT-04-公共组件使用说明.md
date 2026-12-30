# INIT-04 公共组件使用说明

- 日期：2026-12-29（2026-12-30 评审复查整改更新）
- 对应任务：S4-09（D4-09）
- 依赖范围：既有 `ruoyi-common-core`、`ruoyi-common-redis`，未新增 Maven 模块/未升级锁定版本

## 1. 组件目录

| 组件 | 位置 | 使用方式 |
| --- | --- | --- |
| 统一 Trace | `com.ruoyi.common.core.infra.HotelTraceFilter` | Servlet Filter，优先复用 `X-Trace-Id`，否则生成；写入 MDC 与响应头并清理上下文；自动配置 `HotelTraceAutoConfiguration` |
| 敏感数据脱敏 | `com.ruoyi.common.core.infra.HotelSensitiveDataMasker` | 提供手机号、身份证、银行卡、邮箱等通用脱敏；日志/审计只允许输出脱敏后文本 |
| 中间件健康 | `com.ruoyi.common.core.infra.RocketMQHealthIndicator` + `HotelInfraHealthAutoConfiguration` | 在 actuator health 中输出 `rocketMQ` 组件；`hotel.health.rocketmq.enabled` 控制 |
| Redis Key/TTL | `ruoyi-common-redis` 的 `HotelRedisKeyFactory`/`HotelRedisProperties` | 统一前缀、租户/全局隔离、默认 TTL；见 Redis 规范 |
| MQ 幂等 | `com.ruoyi.common.redis.service.HotelMqIdempotency` | token 短锁+续租+Lua 解锁+锁内复查 done；Redis 异常 fail-closed；见 MQ 说明 |
| 通用 Outbox | `com.ruoyi.common.core.outbox.*` | 公共 `HotelOutboxRepository`/`HotelOutboxPublisher`/`HotelOutboxTransport`；认领租约、FAILED、人工 replay；见 MQ 说明 |
| 共享基础设施配置 | Nacos `application-dev.yml` + 各服务 bootstrap import | 统一管理端点、trace、health 等非敏感公共配置 |

## 2. 自动配置

- `HotelTraceAutoConfiguration`、`HotelInfraHealthAutoConfiguration`、`HotelOutboxAutoConfiguration` 已登记到 `ruoyi-common-core` 的 `AutoConfiguration.imports`；
- `HotelRedisKeyAutoConfiguration`、`HotelMqIdempotencyAutoConfiguration` 已登记到 `ruoyi-common-redis` 的 `AutoConfiguration.imports`；
- `HotelOutboxAutoConfiguration` 使用 `@AutoConfiguration(after = {DataSourceAutoConfiguration.class, JdbcTemplateAutoConfiguration.class, DataSourceTransactionManagerAutoConfiguration.class})`：仅在存在 `JdbcTemplate` 时创建仓储；仅在 `publisher-enabled=true` 且仓储存在时创建发布器；`@EnableScheduling` 只随发布器开启；
- 无数据源的 auth/gateway 等模块不会因缺少 `JdbcTemplate` 启动失败，(`HotelOutboxAutoConfigurationTest` 用 `ApplicationContextRunner` 验证)。

## 3. 兼容与测试

- 平台 `PlatformOutboxRepository` 已委托公共 `HotelOutboxRepository`，旧 `PlatformOutboxPublisher`/`PlatformOutboxEvent` 已删除，平台仅保留一套公共发布器 + `PlatformRocketMqOutboxTransport`；`PlatformAuthorizationEventHandler` 使用 `HotelMqIdempotency`，依赖缺失时 fail-closed 抛异常；平台 Nacos `hotel-platform-dev.yml` 已开启 `hotel.outbox.publisher-enabled=true`。
- 平台新增内部运维接口：`GET /internal/outbox/failed`（查询 FAILED）与 `POST /internal/outbox/{id}/replay`（重置为 PENDING 并清零重试次数），仅允许 `aud=hotel-platform` 的 SERVICE 身份。
- 公共组件测试：Trace 2、脱敏 2、RocketMQ Health 2、Outbox AutoConfiguration 3、Outbox Publisher 4、Outbox Repository 6（含并发认领 30 行不重复）、Redis Key 3、MQ 幂等 6，共 28 个；真实 Redis 集成 7 个；平台处理器 3 个、InternalOutboxController 2 个。全量套件 235 tests 通过（32 模块，0 failures/errors/skipped），见测试报告与 `evidence/INIT-04/evidence/s4-11-full-clean-package.log`。

## 4. 限制

- Trace 过滤仅处理 Servlet 请求，Feign/MQ 透传依赖既有 INIT-03/04 事件字段，不改变现有接口契约；
- 公共 Outbox 不自动创建业务表，使用前需运行既有 DDL/迁移（`ht_event_outbox` 沿用 DB V1.3）；
- 旧业务代码未强制全部切换到脱敏器/KeyFactory，只在新增公共组件与后续业务中强制使用；
- 其余 8 个酒店服务当前未启用 Outbox 发布器、无业务消费者；六骨架通过机制测试（Outbox 本地事务提交/回滚、Redis 租户键契约）验证公共组件，不代表 T3-06 业务验收，T3-06 按 m09147 口径后补。
