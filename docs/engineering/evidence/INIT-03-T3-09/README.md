# INIT-03 T3-09 静态检查、依赖与产物

- 执行日期：2026-12-29
- 依据：INIT-03 任务书 V1.2.1 §7.2.9、§5 PROHIBIT-01/06/10/11、B3-009/B3-010
- 结论：**本地检查项通过，S3-09 提交 `f58e920` 的 CI `52440475219` 已成功；S3-09 剩余 MR 与独立评审闭环由 S3-10 完成。** 三条独立 Maven 命令均通过（32 模块、145 个测试、9 个服务 JAR）；最小依赖治理经用户批准并实施后，OSV 对比快照 **新增 HIGH 0、新增 CRITICAL 0**（2 个新增 MODERATE 已记录）。本记录不自行宣布 INIT-03 验收通过。

## 基线与方法

- 基线：tag `INIT-02-baseline`（`395419a61c477fa1579659b8f856db98edcd7dc6`），临时 worktree `%TEMP%\hotel-init02-baseline`。
- 当前树：`feature/INIT-03-data-isolation`；S3-08 已由项目负责人验收；S3-09 依赖治理提交 `e37be2d`、证据提交 `f58e920` 已推送并触发 CI（后续 S3-10 文档提交以分支 HEAD 为准）。
- 依赖对比：baseline/current 分别执行 `mvn -B -f backend/pom.xml -DskipTests package dependency:list -DoutputType=text -DoutputStyle=flat`，按 `group:artifact:jar:version:scope` 去重后求差。旧 `dependency:tree` 的 311→386 口径已作废；治理前 `dependency:list` 口径 280→355 亦已被本次治理后重扫取代。
- OSV：对 `dependency:list` 中非 `com.ruoyi` 的唯一 `group:artifact:version` 调用 `https://api.osv.dev/v1/querybatch`，再取 `/v1/vulns/{id}`，严重级别使用 `database_specific.severity`（GitHub advisory）。
- 命令/输出：`dependency-tree-command.txt`、`dependency-tree-diff.txt`、`platform-remediated-tree.txt`、`osv-scan-command.txt`、`osv-scan-summary.txt`、`git-*.txt`、`secret-artifact-scan.txt`。

## 结果（2026-12-29 最终快照）

| 检查 | 结果 |
|---|---|
| T3-01 三条独立命令 | PASS：`validate`、`clean package`、`test` 均 exit 0 / BUILD SUCCESS；32 模块；145 tests / 0 failures / 0 errors / 0 skipped；9 个酒店服务 JAR |
| 依赖清单（唯一 `GAV+scope`） | baseline 278 → current 363；新增 85、移除 0；未新增 Maven 模块（32 模块不变） |
| 依赖清单（唯一包 `group:artifact:version`） | baseline 274 → current 346 |
| OSV 漏洞 | baseline 274 包 / 78 命中行 / 70 唯一公告；current 346 包 / 80 命中行 / 72 唯一公告；**新增 2 个 MODERATE、0 HIGH、0 CRITICAL；移除/修复 0** |
| B3-009 新增高危漏洞 | **PASS（本快照）：新增 HIGH 0、CRITICAL 0**；当前仍含基线既有 14 个 CRITICAL、29 个 HIGH、29 个 MODERATE，见下方残余风险 |
| B3-009 回归 | PASS：全量 145 测试通过；T3-05 角色撤销/授予消息与 Outbox/消费者回归通过；T3-10 平台/服务回归见 T3-10 证据 |
| 依赖治理审批 | 用户 2026-12-29 批准选项 1（最小依赖治理）；实施、审批与残余风险记录见 [依赖治理审批与实施记录](../../INIT-03-S3-09-依赖治理审批与实施记录.md) |
| git diff --check | 提交前暂存区检查 exit 0；最终快照见 `git-diff-check.txt` |
| 密钥/真实数据扫描 | 最终快照见 `secret-artifact-scan.txt`；历史快照及允许模式说明保留 |
| 构建产物/二进制 | 最终快照见 `secret-artifact-scan.txt`；tracked 文件无 `.jar/.war/.class/.zip` 等构建产物 |
| CI | S3-08 远端 HEAD `20adac8` 的 CI `52432906671` success；**S3-09 提交 `f58e920` 的 CI `52440475219` completed/success（2026-12-29 11:27:32，job `backend-ci`；validate、clean package、test、9 JAR 检查、证据上传均成功）**，见 `ci-run-52440475219.txt` |
| 分支保护 | `branch-protection-develop.json`（`backend-ci` 必需、admin 强制、单人维护 0 审批限制） |

### 依赖治理（8 个原新增 HIGH 的处置）

获批并实施的变更仅限 `backend/hotel-services/hotel-platform/pom.xml`：

- 导入 `io.grpc:grpc-bom:1.75.0`，将 RocketMQ gRPC 传递依赖统一至修复版本（解决 `GHSA-prj3-ccx8-p6x4`）；
- 排除当前实现未使用的 `org.apache.rocketmq:rocketmq-acl`，不再引入 protobuf-java 3.20.1 相关高危（解决 `GHSA-4gg5-vx3j-xwc7`、`GHSA-735f-pc8j-v9w8`、`GHSA-g5ww-5jh7-63cx`）；
- 用维护中的同 API 分支 `at.yawk.lz4:lz4-java:1.17.1` 替换 `org.lz4:lz4-java:1.8.0`（解决 `GHSA-cmp6-m4wj-q63q`、`GHSA-mcr4-qmvw-px4g`、`GHSA-vqf4-7m7x-wgfc`）；
- 升级 `commons-beanutils` 至 `1.11.0`（解决 `GHSA-wxr5-93ph-8wr9`）。

## 残余风险与未完成项

1. 本次最小治理范围外的 2 个新增 MODERATE 为 `io.opentelemetry:opentelemetry-api:1.49.0`（`GHSA-ccrj-gw8r-854m`、`GHSA-rcgg-9c38-7xpx`，RocketMQ 传递依赖），未升级；应记录在 S3-10 自测报告残余风险中，由后续依赖技术债评估。
2. 基线既有 CRITICAL 14 / HIGH 29 不属于本次“新增高危”门禁范围；本记录不宣称全仓库漏洞清零。
3. S3-10 仍需完成：按任务书 §9 的自测报告、说明五要素的 MR、PR CI 与独立评审/项目负责人最终验收；本节 Git/密钥/产物快照为 S3-09 提交前快照。提交前不得把尚未发生的 CI/评审写成通过。
4. 临时 baseline worktree 可在门禁全部结束后清理（`git worktree remove %TEMP%\hotel-init02-baseline`）；目前尚未清理。

## 证据文件

- `git-status.txt`、`git-diff-stat.txt`、`git-diff-check.txt`（最终快照）
- `dependency-tree-command.txt`、`dependency-tree-diff.txt`、`platform-remediated-tree.txt`
- `osv-scan-command.txt`、`osv-scan-summary.txt`
- `secret-artifact-scan.txt`（最终快照）
- `ci-run-52432906671.txt`、`ci-run-52440475219.txt`、`branch-protection-develop.json`
