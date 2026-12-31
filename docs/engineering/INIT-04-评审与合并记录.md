# INIT-04 评审与合并记录

- 日期：2026-12-29（2026-12-30 独立评审与整改批次更新；2026-12-31 最终验收与合并记录更新）
- 分支：`feature/init-04-infrastructure-base`
- 目标分支：`develop`（基线 `04e1036`）
- 当前状态：**项目负责人 2026-12-31 最终验收通过（m13392），B4-001—B4-018 全部 PASS；PR #10 已合并至 `develop`（merge commit `d0fc6c5`，2026-12-30T02:45:21Z）**。独立评审提出的 1 blocker + 5 high + 3 medium 整改已关闭，独立复审确认无 blocker/high/medium，CI 通过。最终验收材料见 [INIT-04-验收记录-2026-12-31](INIT-04-验收记录-2026-12-31.md)。

## 1. 合并请求

- PR：[#10](https://github.com/YuXueMengFa123/hotel-management/pull/10)
- 关联任务：INIT-04（S4-01—S4-14 / B4-001—B4-018）
- 独立复审与项目负责人最终验收均已完成；合并记录见 §3。

## 2. 五要素

1. **影响模块**：`ruoyi-common-core`、`ruoyi-common-redis`、`ruoyi-common-security`、`hotel-platform`、`hotel-ops`、`hotel-services` 父 POM、9 个酒店服务 bootstrap 与部署编排/Nacos 配置/MySQL 初始化文件；未新增 Maven 模块、未改 9 个服务端口。
2. **接口/数据库变更**：无业务 API 契约变更；未修改业务表结构；新增 `ht_event_outbox` 治理所需平台内部端点 `GET /internal/platform/outbox/failed`、`POST /internal/platform/outbox/{id}/replay`（仅 `aud=hotel-platform` 的 SERVICE 上下文）；新增数据库账号初始化脚本与 Nacos 配置；审计表可空迁移沿用 INIT-03 已批准迁移。
3. **测试证据**：2026-12-30 本轮 `HOTEL_REDIS_INTEGRATION=true mvn -B -f backend/pom.xml clean package`：32 模块、235 tests、0 failures/0 errors/0 skipped；真实 Redis 集成 7 用例通过；平台真实 RocketMQ 停 broker → 重试耗尽 FAILED → replay → 消费验签通过；从已跟踪 init 目录空卷初始化 11 schema/11 账号、已有卷重复执行账号脚本数据保持 3/3/3/0；OSV 相对 `e056b33` 新增 HIGH/CRITICAL=0；密钥扫描仅占位符。
4. **配置变化**：`hotel-platform-dev.yml` 开启公共 Outbox 发布器（`hotel.outbox.publisher-enabled=true`），平台专属旧发布器与旧事件类移除；服务专用 DB 账号与非敏感配置集中；Nacos 本地鉴权继续关闭（登记残余风险，生产前必须开启）；Redis/MQ/Outbox 新属性有默认值。
5. **回滚方式**：回退本次整改/实现提交；回退 Nacos 配置与 compose 编排；恢复旧业务行为时保留数据库卷；专用账号为新建可删除或临时切回既有账号；不删除业务卷、不修改业务表结构。

## 3. CI 与独立评审记录

- 首轮实现提交 `b6bbdaf`（PR #10）：pull_request run `52485375936` 与 push run `52485327060` completed/success；后续文档提交以 PR #10 当时 checks 为准（后一次记录为 run `52487933836`/`52487925895` success）。
- 2026-12-30 独立评审（首轮提交 `618f5fe`）结论：**不可进入负责人验收/合并**，列 9 项（1 blocker、5 high、3 medium）。
- 整改提交 `7442ed4`：GitHub CI push run `52663628713`、pull_request run `52663633582` 均 completed/success，见 `docs/engineering/evidence/INIT-04/s4-12-ci-7442ed4.txt`；PR #10 当时 `mergeable_state=clean`。
- 2026-12-30 独立复审（对比 `618f5fe..3599096` / 远端 `7442ed4`，只读静态审查并核对提交日志/运行证据）：**未发现可确认的 blocker/high/medium；上次 9 项全部关闭；可以进入项目负责人验收，本轮代码层面不构成合并阻断**。B4-018 仍以推送后的 GitHub CI、独立复审签认及项目负责人最终验收闭环，复审不替代验收。
- 2026-12-31 项目负责人最终验收：回复“验收通过”（m13392），B4-001—B4-018 全部 PASS，见 [验收记录](INIT-04-验收记录-2026-12-31.md)。
- 合并：PR #10 已合并至 `develop`，PR 状态 `closed/merged`，合并时间 2026-12-30T02:45:21Z（北京时间 10:45:21），合并人 `YuXueMengFa123`，merge commit `d0fc6c5fe09962ff9b7540a4745bc5ce5f3a0fbc`；合并前 head `e44e8d5`，其 push/PR CI `52664541978`/`52664546970` 均 success。`main` 保持 `46f8773` 未改动。合并时间早于负责人最终验收回复时间（2026-12-31 10:02:30 +08:00），两项均已闭环记录。

## 4. 独立评审问题与整改对照（2026-12-30）

| 编号 | 级别 | 问题摘要 | 整改与证据 |
| --- | --- | --- | --- |
| B1 | blocker | `deploy/local/.gitignore` 的 `init/*` 忽略 MySQL 初始化 SQL 与账号脚本，干净克隆无法初始化 | `.gitignore` 改为显式放行 4 个初始化文件；4 文件已在提交 `7442ed4` 中跟踪，干净导出目录的文件 blob 与提交树一致（`72f579a`/`8730aa3`/`755a4c0`/`6b1dd83`）；空卷/已有卷验证见 `s4-04-clean-export-init.txt` |
| H1 | high | `HotelOutboxAutoConfiguration` 缺 `@AutoConfigureAfter(DataSource/JdbcTemplate/DataSourceTransactionManagerAutoConfiguration)` | 自动配置类补齐 after；`HotelOutboxAutoConfigurationTest` 3/3 通过（含普通场景创建、缺依赖场景、定时任务可调度） |
| H2 | high | `HotelMqIdempotency` 锁语义缺陷；`PlatformAuthorizationEventHandler` 缺幂等 Bean 时可跳过幂等 | 唯一 token 锁、20s Lua 续租、Lua compare-delete 解锁、锁后复查 done、Redis 异常 fail-closed；handler 缺 Bean 直接抛异常并新增测试；6 单测 + 7 真实 Redis 集成通过 |
| H3 | high | Outbox 达最大重试仍 PENDING+24h，无 FAILED/DLQ/人工重放/告警 | `markFailed` + `status=FAILED`；新增 `findFailed` 与仅 SERVICE 的 `GET /internal/outbox/failed`、`POST /internal/outbox/{id}/replay`；真实停 broker 重试→FAILED→replay→消费验签见 `s4-08-outbox-runtime-failure-replay.txt`；无自动告警仍列为已知边界 |
| H4 | high | 公共 Outbox 未接入任何运行服务，六骨架无机制测试 | 平台委托公共 `HotelOutboxRepository`，移除 `PlatformOutboxPublisher`/`PlatformOutboxEvent`，公共 `HotelOutboxPublisher` + `PlatformRocketMqOutboxTransport` 已启用；六骨架各 2 个机制测试通过（共 12），业务入口按 m09147/T3-06 口径后续补验 |
| H5 | high | 发布器无认领租约，多实例重复发送 | 新增 `claimDue`（MySQL `FOR UPDATE SKIP LOCKED`、H2 `FOR UPDATE`）、300s `leaseUntil` 写回 `next_retry_time`，`markPublished`/`markRetry`/`markFailed` 以租约值条件更新；Repository 并发认领测试 6/6 通过 |
| M1 | medium | 真实 RocketMQ 生产/消费/失败/重启证据不足 | 平台真实栈 T3-05 角色撤销/授予 SUCCESS、消费验签通过；新增停 broker 故障与恢复 replay 的运行证据；消息消费侧 broker DLQ 仍为 RocketMQ 自带机制+运维流程 |
| M2 | medium | Redis 仅 mock，缺真实跨租户/超时/序列化/重连测试 | 新增 `HotelRedisIntegrationTest` 7 个用例（真实 Redis）：键隔离、TTL、跨租户不覆盖、幂等跨键隔离、释放后重入、故障/重连恢复、序列化；`HOTEL_REDIS_INTEGRATION=true` 运行通过 |
| M3 | medium | 已有数据卷重复执行/异常恢复/账号幂等未验证 | 同一临时 MySQL 数据卷已有 3 条租户/会员数据时再次执行账号脚本 exit 0、数据 3/3/3/0 保持，stop/start 后再次核验；`s4-04-clean-export-init.txt`。异常恢复类场景同时由真实 Redis 故障恢复覆盖 |

## 5. 已知边界

- Nacos 本地鉴权关闭为登记残余风险，生产启用前必须整改。
- 六骨架服务无业务入口，T3-06 业务验证沿用 m09147 已验收的“后续补验”口径；本阶段仅机制级验证。
- Outbox FAILED 事件通过内部接口人工 replay；没有自动告警/自动重放；消费侧 DLQ 由 RocketMQ broker 机制与运维承接。
- OSV 新增 HIGH/CRITICAL=0；当前树仍含基线既有 14 CRITICAL/29 HIGH/29 MODERATE，另案管理。
