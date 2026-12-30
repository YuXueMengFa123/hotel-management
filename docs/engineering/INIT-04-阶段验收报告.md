# INIT-04 阶段验收报告（自测稿）

- 日期：2026-12-29（2026-12-30 独立评审批次复查整改更新）
- 阶段：INIT-04 基础设施与公共组件底座（实施任务书 V1.0）
- 结论：**独立评审提出的 1 blocker + 5 high + 3 medium 整改已落代码/测试/证据，整改提交 CI 通过且独立复审无阻断；当前等待项目负责人最终验收**。B4-018 以最终验收记录闭环。

## 1. 验收条目对照

| 编号 | 验收项 | 自测状态 | 主要证据 |
| --- | --- | --- | --- |
| B4-001 | 阶段基线可追溯 | 通过 | 基线报告 + `evidence/INIT-04/evidence/s4-11-full-clean-package.log` |
| B4-002 | 设计基线一致 | 通过 | 基线差异核验报告；差异/残余风险已登记 |
| B4-003 | 基础设施可重复部署 | 通过 | 重启/健康证据；从已跟踪 init 脚本导出的空卷初始化与已有卷重跑证据 |
| B4-004 | 密钥与配置安全 | 通过 | 密钥扫描仅占位符；Nacos 鉴权关闭作为本地残余风险另行列明 |
| B4-005 | MySQL Schema 与数据源正确 | 通过 | 专用账号连接 processlist；9 个服务 db=UP |
| B4-006 | 数据库账号最小权限 | 通过 | 11 个专用账号、自库可读/跨库 denied |
| B4-007 | 数据库初始化安全 | 通过 | `s4-04-clean-export-init.txt`：已跟踪 SQL/账号脚本空卷初始化 11 schema/11 账号、重复账号脚本 exit 0、同卷重启数据保持 3/3/3/0 |
| B4-008 | Redis 接入规范统一 | 通过 | Redis 使用规范；6 个 MQ 幂等单测 + 7 个真实 Redis 集成用例（含恢复/重连） |
| B4-009 | Redis 租户隔离有效 | 通过 | `HotelRedisKeyFactoryTest` + `HotelRedisIntegrationTest` 真实 Redis 下 UTF-8 租户 key 隔离、TTL 与跨租户不覆盖 |
| B4-010 | Nacos 配置管理正确 | 通过（本地） | 13 份配置清单；9 服务配置导入/健康；Nacos 鉴权关闭为登记风险 |
| B4-011 | 服务注册发现正常 | 通过 | gateway 健康显示 12 个服务，9 个服务 discovery=UP |
| B4-012 | MQ 接入符合批准设计 | 通过 | RocketMQ 5.3.1/starter 2.3.5；health rocketMQ=UP；真实 broker STOP 后 FAILED、恢复后 replay 消费验签 |
| B4-013 | Outbox 本地事务正确 | 通过 | 平台公共 Outbox 真实 T3-05 + 故障重放；六骨架各 2 个机制测试验证本地事务提交/回滚；通用 Repository 并发认领测试 |
| B4-014 | 消息投递与消费可恢复 | 通过 | 发布器租约/退避/FAILED/人工 replay；幂等锁续租与失败释放；真实 Redis 故障后恢复；RocketMQ 消费失败仍由 broker 重试/DLQ 承接（无自动告警） |
| B4-015 | 公共组件行为统一 | 通过 | 公共组件说明；28 个公共组件测试 + 7 个真实 Redis 集成测试；平台旧发布器已移除 |
| B4-016 | INIT-03 能力无回归 | 通过 | 235 tests（含真实 Redis 集成）；T3-06 沿用 m09147 已验收缺口口径，未冒充全量 |
| B4-017 | 九服务构建与接入通过 | 通过 | 全量构建日志（32 模块，BUILD SUCCESS）、九服务健康证据 |
| B4-018 | 阶段交付与质量门禁 | **自测通过（待项目负责人最终验收）** | 整改提交 `7442ed4` 的 GitHub CI（`52663628713`/`52663633582`）均 success；独立复审 9 项全部关闭、无 blocker/high/medium；第二阶段合并需项目负责人最终验收，见评审与合并记录 |

## 2. 已知边界与残余风险

1. Nacos 本地鉴权关闭：生产启用前必须补配置发布/客户端登录凭据与回归；计入部署前整改清单。
2. T3-06 六个骨架服务无业务入口的 T3-06 业务验证按 m09147 验收口径延期补验；本阶段补了机制级测试，不代表业务验收。
3. Outbox 达到最大重试后置为 `FAILED`，可通过平台内部接口查询并人工 replay；没有自动告警/自动重放，消费侧 RocketMQ broker DLQ 仍需运维按 RocketMQ 控制台/日志处置。
4. 未清空本地主数据卷重来整套 compose；用从已跟踪 init 脚本导出的独立空数据卷验证 MySQL 初始化，并在同卷已有数据上重复执行账号脚本和重启，避免破坏 INIT-03 验收数据。
5. OSV 相对 `e056b33` 新增 HIGH/CRITICAL=0；当前树仍有基线既有 14 CRITICAL/29 HIGH/29 MODERATE，另案管理，不在本阶段宣称修复。

## 3. 交付物索引

- 实施基线与设计差异：`docs/engineering/INIT-04-实施基线与设计差异核验报告.md`
- 部署配置、DB、Redis、Nacos、MQ/Outbox、公共组件：同目录 `INIT-04-*.md`
- 测试与安全：`docs/engineering/INIT-04-测试与安全检查报告.md`
- 评审与合并记录：`docs/engineering/INIT-04-评审与合并记录.md`
- 原始证据：`docs/engineering/evidence/INIT-04/`
