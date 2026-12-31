# INIT-04 测试与安全检查报告

- 日期：2026-12-29（2026-12-30 独立评审批次复查整改更新）
- 对应任务：S4-10（D4-10）、S4-11 回归证据
- 证据目录：`docs/engineering/evidence/INIT-04/`

## 1. 自动化测试

命令：`HOTEL_REDIS_INTEGRATION=true mvn -B -f backend/pom.xml clean package`（2026-12-30，exit 0）

结果：BUILD SUCCESS（32 模块，03:08）；**235 tests，0 failures，0 errors，0 skipped**。

| 模块 | 用例数 | 说明 |
| --- | ---: | --- |
| ruoyi-common-core | 108 | 含公共组件新增测试（Trace/脱敏/Health/Outbox 自动配置/Publisher/Repository）及既有测试 |
| ruoyi-common-redis | 19 | 含 Redis Key 3、MQ 幂等 6、真实 Redis 集成 7（`HOTEL_REDIS_INTEGRATION=true`）、既有租户版本 3 |
| ruoyi-common-security | 2 | 既有 |
| ruoyi-auth | 34 | 既有回归 |
| ruoyi-gateway | 12 | 既有回归 |
| hotel-platform | 29 | 含公共 Outbox 接入、FAILED/replay 控制器 2、事件处理器 3 |
| hotel-merchant | 9 | 既有回归 |
| hotel-product / inventory / order / trade / member / message | 各 2，共 12 | 六个骨架服务基础设施机制测试（Outbox 本地事务提交/回滚、Redis 租户键契约） |
| hotel-ops | 10 | 既有审计写入回归 |

公共组件新增明细：Trace 2、脱敏 2、RocketMQ Health 2、Outbox AutoConfiguration 3、Publisher 4、Repository 6、Redis Key 3、MQ 幂等 6，共 28 个；另有真实 Redis 集成 7 个（见 `s4-08-outbox-and-redis-tests.txt`）。

日志：`docs/engineering/evidence/INIT-04/evidence/s4-11-full-clean-package.log`；汇总：`evidence/INIT-04/s4-11-test-summary.txt`。普通 CI 环境未提供本地 Redis，真实的 7 个 Redis 集成用例仅在 `HOTEL_REDIS_INTEGRATION=true` 时启用；CI 上的跳过不代替本报告带真实 Redis 的本地运行证据。

## 2. 部署与基础设施验证

| 项目 | 命令/方法 | 结果 | 证据 |
| --- | --- | --- | --- |
| compose 语法与服务清单 | `docker compose -f deploy/local/docker-compose.yml config --quiet` / `config --services` | 通过；20 个服务 | `s4-03-compose-config-check.txt`、`s4-03-compose-services.txt` |
| 本地 12 个应用启动与重启 | 重新构建 jar 后逐个重启/等待健康 | auth/gateway/system 与 9 个酒店服务全部 healthy | `s4-03-compose-ps.txt` |
| 9 个酒店服务健康 | `http://127.0.0.1:9301..9309/actuator/health` | 全部 UP；db、redis、rocketMQ、discovery 均 UP；Gateway 发现 12 个服务 | `s4-10-nine-services-health.txt` |
| 新数据卷 MySQL 初始化 | 从已跟踪的 `deploy/local/init/mysql`（git stage 导出目录）启动独立 MySQL 空卷 | 首次启动创建 11 个目标 schema、11 个专用账号；sys_user=2、ht_tenant=3；账号脚本重复执行 exit 0 | `s4-04-clean-export-init.txt` |
| 已有数据卷重复启动/账号幂等 | 同一临时 MySQL 容器已有 3 条 tenant、3 条会员数据，再执行账号脚本，再 stop/start | 退出码 0，数据保持 3/3/3/0，应用账号可连接 | `s4-04-clean-export-init.txt` |
| 数据库账号最小权限 | 11 个账号 self-schema 连接成功，跨库查询被 denied | 通过 | `s4-04-db-accounts.txt` |
| 公共 Outbox 运行时故障/重放 | 平台真实服务 + MySQL + RocketMQ；停 broker 触发最大重试 FAILED，查询并人工 replay | T3-05 撤销/授予 SUCCESS、消费验签；故障事件 10:03:28 FAILED → replay 后 10:04:28 SUCCESS、消费验签；最终健康 UP | `s4-08-outbox-runtime-failure-replay.txt` |

未执行全栈“清空主数据卷重建”：为避免破坏 INIT-03 验收数据，只对 MySQL 初始化路径使用独立临时数据卷验证；本地主栈已通过完整重启验证。

## 3. 安全与依赖检查

### 3.1 依赖漏洞（OSV）

- 基线：`e056b33`（INIT-03 分支基线）；当前树：本报告对应 INIT-04 工作树（POM 未在复查整改后变化）。
- 方法：两个 worktree 分别执行 `mvn ... dependency:list -DoutputType=text -DoutputStyle=flat`，按 `group:artifact:version` 去重后用 OSV `querybatch` + `/v1/vulns` 查询，严重级取 GitHub advisory 的 `database_specific.severity`。
- 结果：baseline 349 个依赖包 / 94 命中行 / 86 个唯一公告；current 347 个依赖包 / 80 命中行 / 72 个唯一公告；**新增=0，移除/修复=14；新增 HIGH=0、CRITICAL=0**。
- 当前树既有公告按唯一公告统计：14 CRITICAL、29 HIGH、29 MODERATE（均为基线既有项，既有风险另案管理，不冒充已修复）。
- 证据：`s4-12-osv-summary.txt`、`s4-12-dependency-osv.md`。

### 3.2 密钥与工作区检查

- 检查范围：相对评审前提交 `618f5fe` 的最终改动新增行（`git diff 618f5fe`，排除 `docs/engineering/evidence/` 下记录扫描结果的证据文件本身）。
- 规则：私钥标记、`password/secret/token/api_key/access_key` 赋值、非占位符凭据赋值。
- 结果以 `s4-12-secret-scan.txt` 为准（扫描最终改动新增的 6,312 行）：私钥/云端令牌前缀命中 0、潜在凭据命中 0、允许的环境变量占位符命中 6；无真实密钥、无 `.env`、无私钥内容。上一轮首提时 `.env.example` 的两个 `replace-with-...` 占位符已在前一轮记录中说明。
- 本轮还清理了新纳入 Git 的 `deploy/local/init/mysql/01-ry-config.sql` 中上游演示配置的明文默认口令（改为 `${...}` 环境变量占位符并重算 MD5）；干净卷复验确认初始化配置中已不存在这些演示默认口令（详见 `s4-04-clean-export-init.txt`）。
- `git diff --cached --check` 结果见 `s4-12-git-diff-check.txt`；本阶段未修改 `docs/project-deliverables` 下已批准任务书/设计文件。

## 4. 回归与边界说明

- 既有 INIT-03 测试（185 个）随本次 235 tests 全部通过（其中 `HOTEL_REDIS_INTEGRATION=true` 运行真实 Redis 集成用例）；登录、租户上下文、审计等既有入口行为未修改。
- T3-06 的 6 个骨架服务仍无业务入口，按用户 m09147 已验收口径“当前无业务入口、后续补验”；本阶段补了六个骨架服务的 Outbox 本地事务/Redis 键机制测试与启动、健康、配置证据，不宣称 T3-06 业务全量通过。
- Nacos 鉴权关闭属于已登记的本地残余风险，不影响本次配置读取/发现验证，但生产前必须整改。
- Outbox 重试/死信处理：单测覆盖失败退避、幂等、重复消息、FAILED 标记、并发认领；真实 RocketMQ 故障注入覆盖 STOP broker → FAILED → 查询 → replay → 消费成功。消费侧 RocketMQ broker 重试队列/DLQ 仍为 RocketMQ 自带机制+运维流程，本阶段无自动表/自动告警。

## 5. 自测结论

本轮复审整改后，自动化测试（含真实 Redis 集成）、公共 Outbox 真实 MQ 故障/重放、MySQL 干净导出初始化/已有卷重复执行、部署健康、依赖安全与回归检查均通过；存在上述已说明的本地残余风险与范围边界。整改提交 `7442ed4` 已推送并通过 GitHub CI（run `52663628713`/`52663633582`），独立复审已确认 9 项关闭且无新阻断；项目负责人于 2026-12-31 最终验收通过（m13392），最终验收记录见 [INIT-04-验收记录-2026-12-31](INIT-04-验收记录-2026-12-31.md)。本报告不自宣代替验收结论。
