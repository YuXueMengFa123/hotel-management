# INIT-03 T3-09 静态检查、依赖与产物

- 执行日期：2026-12-29（S3-10 独立评审修复后复扫）
- 依据：INIT-03 任务书 V1.2.1 §7.2.9、§5 PROHIBIT-01/06/10/11、B3-009/B3-010
- 结论：**本地检查项通过；S3-09 与 S3-10 评审修复均已提交并推送；评审修复提交 `1f9d653`（本地等价 `b502401`）的 push/PR CI 均为 success。** 三条独立 Maven 命令均通过（32 模块、185 个测试、9 个服务 JAR）；最小依赖治理经用户批准并实施后，相对分支基线 `e056b33` 的 OSV 快照 **新增 HIGH 0、新增 CRITICAL 0、新增任意级别 0、移除/修复 14**。本记录不自行宣布 INIT-03 验收通过。

## 基线与方法

- 依赖/OSV 基线：`e056b33`（S3-06 合入后、S3-07/S3-08 开始前的分支基线，包含 RocketMQ 代码），临时 worktree `%TEMP%\hotel-s3-06-base`。`INIT-02-baseline`（`395419a61c477fa1579659b8f856db98edcd7dc6`）仍为任务书冻结标签与祖先校验对象；初始 274 包/78 命中行的对比仅作早期历史，已被本基线口径取代。
- 当前树：`feature/INIT-03-data-isolation`；S3-09 依赖治理提交 `e37be2d`、证据提交 `f58e920`，后续文档提交 `e8bf661` 均已推送；评审修复本地 `b502401` / 远端等价 `1f9d653` 已推送并触发 push/PR CI 成功；后续仅文档/证据收尾提交以 PR #7 最新 Checks 为准。
- 依赖对比：baseline/current 分别执行 `mvn -B -f backend/pom.xml -DskipTests package dependency:list -DoutputType=text -DoutputStyle=flat`，按 `group:artifact:jar:version:scope` 去重后求差，同时记录唯一包 GAV。旧 `dependency:tree` 口径已作废。
- OSV：对 `dependency:list` 中非 `com.ruoyi` 的唯一 `group:artifact:version` 调用 `https://api.osv.dev/v1/querybatch`，再取 `/v1/vulns/{id}`，严重级别使用 `database_specific.severity`（GitHub advisory）；基线 `e056b33` 与当前在同一次运行中查询。
- 命令/输出：`dependency-tree-command.txt`、`dependency-tree-diff.txt`、`platform-remediated-tree.txt`、`osv-scan-command.txt`、`osv-scan-summary.txt`、`git-*.txt`、`secret-artifact-scan.txt`。

## 结果（S3-10 评审修复后快照）

| 检查 | 结果 |
|---|---|
| T3-01 三条独立命令 | PASS：`validate`、`clean package`、`test` 均 exit 0 / BUILD SUCCESS；32 模块；185 tests / 0 failures / 0 errors / 0 skipped；9 个酒店服务 JAR |
| 依赖清单（唯一 `GAV+scope`） | baseline `e056b33` 366 → current 363；新增 14、移除 17；未新增 Maven 模块（32 模块不变） |
| 依赖清单（唯一包 `group:artifact:version`） | baseline 349 → current 346；新增 14、移除 17 |
| OSV 漏洞 | baseline 349 包 / 94 命中行 / 86 唯一公告；current 346 包 / 80 命中行 / 72 唯一公告；**新增 0（含 HIGH 0、CRITICAL 0）、移除/修复 14** |
| B3-009 新增高危漏洞 | **PASS（本快照）：新增 HIGH 0、CRITICAL 0**；当前仍含既有 14 个 CRITICAL、29 个 HIGH、29 个 MODERATE，见下方残余风险 |
| B3-009 回归 | PASS：全量 185 测试通过；T3-05 角色撤销/授予消息与 Outbox/消费者回归通过；T3-10 平台/服务回归见 T3-10 证据 |
| 依赖治理审批 | 用户 2026-12-29 批准选项 1（最小依赖治理）；实施、审批与残余风险记录见 [依赖治理审批与实施记录](../../INIT-03-S3-09-依赖治理审批与实施记录.md) |
| 评审修复 | 只读独立评审 9 条意见已处理：SQL 注释/schema 限定/ON DUPLICATE KEY 校验、MyBatis `query(6 args)`/`queryCursor` 覆盖、审计字段与敏感值校验、商户范围上下文绑定、OSV 基线修正、T3-11 文档真实测试清单、报告验收口径；见 [MR 评审记录](../../INIT-03-S3-10-合并请求与评审记录.md) |
| git diff --check | 提交前暂存区检查通过；最终快照见 `git-diff-check.txt` |
| 密钥/真实数据扫描 | 最终快照见 `secret-artifact-scan.txt`；历史快照及允许模式说明保留 |
| 构建产物/二进制 | 最终快照见 `secret-artifact-scan.txt`；本次 staged 变更新增 0 个构建产物；全库 tracked 含 2 个既有交付包 ZIP（`docs/project-deliverables` 下基线文档资产，非构建产物） |
| CI | S3-08 远端 CI `52432906671` success；S3-09 提交 `f58e920` 的 CI `52440475219` completed/success；评审修复提交 `1f9d653` 的 push run `52445794275` 与 pull_request run `52445799221` 均 completed/success（job backend-ci 全步骤成功） |
| 分支保护 | `branch-protection-develop.json`（`backend-ci` 必需、admin 强制、单人维护 0 审批限制） |

### 依赖治理（原新增的 8 个 HIGH 的处置）

获批并实施的变更仅限 `backend/hotel-services/hotel-platform/pom.xml`：

- 导入 `io.grpc:grpc-bom:1.75.0`，将 RocketMQ gRPC 传递依赖统一至修复版本（解决 `GHSA-prj3-ccx8-p6x4`）；
- 排除当前实现未使用的 `org.apache.rocketmq:rocketmq-acl`，不再引入 protobuf-java 3.20.1 相关高危（解决 `GHSA-4gg5-vx3j-xwc7`、`GHSA-735f-pc8j-v9w8`、`GHSA-g5ww-5jh7-63cx`）；
- 用维护中的同 API 分支 `at.yawk.lz4:lz4-java:1.17.1` 替换 `org.lz4:lz4-java:1.8.0`（解决 `GHSA-cmp6-m4wj-q63q`、`GHSA-mcr4-qmvw-px4g`、`GHSA-vqf4-7m7x-wgfc`）；
- 升级 `commons-beanutils` 至 `1.11.0`（解决 `GHSA-wxr5-93ph-8wr9`）。

## 残余风险与未完成项

1. 相对 `e056b33` 新增公告为 **0**；`io.opentelemetry:opentelemetry-api:1.49.0` 的 2 个 MODERATE 在基线 `e056b33` 中已存在，不是 S3-07/08 引入。早期相对 INIT-02 旧基线记录的“2 个新增 MODERATE”口径已作废，现按正确基线重算。
2. 当前仍含既有 CRITICAL 14 / HIGH 29 / MODERATE 29（`e056b33` 已有的依赖风险）；不属于本次“新增高危”门禁范围。本记录不宣称全仓库漏洞清零，后续依赖技术债另行评估。
3. 评审修复提交 `1f9d653` 的 `backend-ci` 已通过、评审意见已闭环；项目负责人已按任务书 §10 给出最终验收通过（m10656）；PR #7 已合入 `develop`（merge commit `b7cde191`）；最终验收记录 `eec7d2be` 的 push/PR CI `52450470748`/`52450477561` 均 success（证据见同目录 `ci-run-52450470748.txt`、`ci-run-52450477561.txt`）。
4. 临时 baseline worktree（`%TEMP%\hotel-s3-06-base`、`%TEMP%\hotel-init02-baseline`）可在门禁全部结束后清理；目前尚未清理。

## 证据文件

- `git-status.txt`、`git-diff-stat.txt`、`git-diff-check.txt`（快照）
- `dependency-tree-command.txt`、`dependency-tree-diff.txt`、`platform-remediated-tree.txt`
- `osv-scan-command.txt`、`osv-scan-summary.txt`
- `secret-artifact-scan.txt`
- `ci-run-52432906671.txt`、`ci-run-52440475219.txt`、`ci-run-52445794275.txt`、`ci-run-52445799221.txt`、`branch-protection-develop.json`
