# INIT-04 实施基线与设计差异核验报告

- 日期：2026-12-29（2026-12-30 评审整改复查更新）
- 分支：`feature/init-04-infrastructure-base`（从 `develop` 的 `04e1036` 创建）
- 任务书：`INIT-04_基础设施与公共组件底座实施任务书_V1.0.md`（经评审通过，见验收记录）
- 对应任务：S4-01、S4-02（D4-01、D4-02）

## 1. 基线核验

| 项目 | 核验结果 |
| --- | --- |
| `develop` 基线 | `04e1036`，包含 INIT-03 PR #9 合并；本阶段所有修改均在此之后 |
| `main` | `46f8773`，仅作发布参考，不作为本阶段实施基线 |
| 工作分支 | `feature/init-04-infrastructure-base`；本阶段提交前工作区仅有 INIT-04 待提交改动 |
| 模块 | 根 `backend/pom.xml` 共 32 个 Maven 模块；9 个酒店服务端口 9301-9309 未变 |
| 技术栈 | Java 17（本机 JDK 21 运行构建）、Spring Boot 3.5.16、Spring Cloud 2025.0.3、Spring Cloud Alibaba 2025.0.0.0、RuoYi-Cloud 3.6.9，不升级锁定版本 |
| 容器栈 | MySQL 8.0、Redis 7、Nacos v3.0.2、RocketMQ 5.3.1，均使用 `deploy/local/docker-compose.yml` 本地栈 |
| 基线构建 | S4-01 时点：`mvn -B -f backend/pom.xml clean package`：BUILD SUCCESS，32 模块，203 tests / 0 failures / 0 errors；2026-12-30 评审整改后最终回归：`HOTEL_REDIS_INTEGRATION=true mvn -B -f backend/pom.xml clean package`，235 tests / 0 failures / 0 errors；日志见 `docs/engineering/evidence/INIT-04/evidence/s4-11-full-clean-package.log` |

## 2. 设计与现状差异矩阵

| 设计/任务书要求 | 实施前现状 | INIT-04 处理后 | 状态 |
| --- | --- | --- | --- |
| 9 个酒店服务可独立启动、健康检查可用 | 平台/商户/运维已运行，6 个骨架服务只有启动类/bootstrap，compose 未完整纳入；健康检查为 TCP 或空 | 9 个服务全部纳入 compose；统一 `spring-boot-starter-actuator` 与 `/actuator/health`，健康结果含 db、redis、rocketMQ、discovery | 已实现并运行验证 |
| 公共组件以 `ruoyi-common` 复用，不新增 Maven 模块 | common-core/redis/security 已有，但缺通用 Trace、脱敏、Outbox、MQ 幂等、Redis Key 规范 | 在既有模块内新增公共组件与自动配置，未新增模块、未改版本锁定 | 已实现 |
| MySQL 使用专用账号、最小权限 | 多数服务使用 root，`GM_DB_PASSWORD` 同时用于 MySQL/Nacos/服务 | 新增 `99-create-app-accounts.sh`，为 `ruoyi_system`、9 个 `hotel_*` 服务及 `hotel_nacos` 建立专用账号并按库授权 | 已实现并运行验证 |
| Redis Key 统一前缀、TTL、租户隔离 | 键名分散，缺少统一构造器 | 新增 `HotelRedisProperties`/`HotelRedisKeyFactory`（`hotel` 前缀、租户与全局命名空间、TTL、输入校验）与 MQ 幂等辅助类 | 已实现，已有旧键保持兼容 |
| Nacos 配置与发现本地可用 | Nacos 配置已发布，但部分服务未导入共享配置；Nacos 鉴权关闭 | 9 个酒店服务 bootstrap 统一导入 `application-dev.yml`；共享配置导入验证 Nacos 鉴权的 3 环节问题已登记 | 本地通过，Nacos 鉴权关闭作为本地残余风险 |
| RocketMQ/Outbox 统一机制 | 仅平台有 Outbox 发布器与事件处理器；无公共 Outbox | common-core 新增 `HotelOutboxEvent`/`HotelOutboxRepository`/`HotelOutboxPublisher`/`HotelOutboxTransport`/`HotelOutboxProperties`；平台改为委托公共仓储与公共发布器（旧 `PlatformOutboxPublisher`/`PlatformOutboxEvent` 已移除），新增租约认领、FAILED 状态与人工 replay；平台消费幂等接入公共 `HotelMqIdempotency` | 已实现；其余 8 个服务当前不启用发布器，六骨架有本地事务/Redis 键机制测试 |
| 配置集中、支持本地/部署配置切换 | compose 与 Nacos 配置存在各自 `GM_DB_PASSWORD`/root 配置 | compose 与 Nacos 使用专用账号环境变量；保留 `.env` 不提交密钥 | 已实现（Nacos 鉴权除外） |
| 迁移与数据库变更可回滚 | 已有迁移脚本规范；本阶段需新增账号初始化 | 新增账号初始化脚本；不修改业务表结构；审计表可空变更沿用已批准迁移 `database/migration/20261228_audit_log_tenant_nullable.sql` | 已满足 |
| 回归与安全门禁 | INIT-03 已 185 tests；新增公共组件需回归 | 最终 235 tests 全部通过（含真实 Redis 集成 7 个）；OSV 以 `e056b33` 基线与当前依赖对比，新增 HIGH/CRITICAL = 0；全量明细见测试与安全报告 | 已实现并验证；整改提交 `7442ed4` CI success、独立复审无阻断；项目负责人 2026-12-31 最终验收通过 |

## 3. 设计偏差与处理决定

1. **Nacos 鉴权未开启**：本地 compose 仍保持 `NACOS_AUTH_ENABLE=false`（`deploy/local/nacos/application.properties` 中 `nacos.core.auth.enabled=false`），因为开启后 `hotel-config-init`、`publish-configs.sh` 与各服务均需同步切换登录凭据，超出本阶段“可逆、低风险”最小改动范围。处理：作为本地开发残余风险登记；生产环境必须开启 Nacos 鉴权并改用环境变量/密钥管理，列入部署前检查项。
2. **6 个骨架服务无业务入口**：按用户 m09147 已验收口径，T3-06 的“当前无业务入口，后续补验”继续适用；INIT-04 对其提供公共组件、启动、健康与配置纳入，未新增业务接口。
3. **平台 Outbox 接入**：平台 `PlatformOutboxRepository` 已委托公共 `HotelOutboxRepository`（表 `ht_event_outbox`），平台专用发布器与旧事件类已删除，由公共 `HotelOutboxPublisher` 通过 `PlatformRocketMqOutboxTransport` 发送，避免双发；平台新增 `GET /internal/outbox/failed` 与 `POST /internal/outbox/{id}/replay`（仅 SERVICE 上下文），不新增业务表结构。其余 8 个服务当前未启用发布器、无业务消费者。
4. **审计表 tenant_id 可空**：沿用 INIT-03 已批准迁移，不重复变更；INIT-04 只验证基线迁移脚本与本地表一致。

## 4. 结论

S4-01 与 S4-02 的基线、差异、风险和处置已形成本报告，并已按 2026-12-30 独立评审整改更新。项目负责人于 2026-12-31 最终验收通过（m13392），B4-001—B4-018 全部 PASS；验收结论与合并信息见 [INIT-04-验收记录-2026-12-31](INIT-04-验收记录-2026-12-31.md)。
