# INIT-03 T3-09 静态检查、依赖与产物

- 执行日期：2026-12-29
- 依据：INIT-03 任务书 V1.2.1 §7.2.9、PROHIBIT-01/06/10
- 结论：**本轮 S3-08 范围的 diff 检查、依赖树对比、密钥/产物扫描已留档；完整 T3-09（S3-08 远端 CI、保护分支与 MR 五要素）尚未办理，不能宣布 T3-09/INIT-03 全量 PASS。**

## 基线与方法

- 基线：tag `INIT-02-baseline`（`395419a61c477fa1579659b8f856db98edcd7dc6`），临时 worktree `%TEMP%\hotel-init02-baseline`。
- 当前树：`feature/INIT-03-data-isolation`（S3-07 文档提交 `07a78c3`；S3-08 已提交并推送：本地 `60e36e8`/`ab49408`，远端 `1000849`/`ffd6510`，树一致）。本页与 `git-*.txt` 是 S3-08 提交前的扫描快照；S3-08 尚未创建 PR/合并。
- 依赖对比：分别执行 `mvn -B -f backend/pom.xml dependency:tree -DoutputType=text`，按 `groupId:artifactId:type:version` 去重后求差。
- 命令/输出：`dependency-tree-command.txt`、`dependency-tree-diff.txt`、`git-status.txt`、`git-diff-stat.txt`、`git-diff-check.txt`、`secret-artifact-scan.txt`。

## 结果（本轮快照）

| 检查 | 结果 |
|---|---|
| 依赖树（唯一 GAV） | baseline 311 → current 386；新增 75、移除 0；无已锁定依赖版本回退；未新增 Maven 模块（32 模块不变） |
| git diff --check | exit 0，无空白错误；仅 LF/CRLF 转换提示（Windows？见输出） |
| 密钥扫描 | 未发现真实 PEM/私钥、GitHub token、AWS key、真实 `.env`；仅条件配置键名、PEM 头字符串处理代码与 `.env.example` 占位符 |
| 构建产物/二进制 | 无 tracked 的 `.jar/.war/.class/.log/.zip`；`target/` 未入库 |
| S3-08 依赖来源 | `hotel-merchant` 新增 Nacos/JDBC/MySQL/common-core/api-system 与测试依赖；平台既有 RocketMQ/Nacos 依赖不变版本；无新增版本号（继承 BOM/父 POM） |

说明：依赖差异包含 S3-03—S3-08 全部未合并到基线的依赖变化，并非只有 S3-08；完整逐项差异以 `dependency-tree-diff.txt` 为准。`git-diff-stat.txt` 与 `git-status.txt` 是暂存前/暂存时快照，最终提交内容以 Git 分支页为准。

## 仍然缺失的 T3-09 事项

1. S3-08 尚未创建 PR，远端 CI 未对本轮提交重新触发；`.github/workflows/backend-ci.yml` 仍按既有规则执行。
2. 保护分支/单人维护审批限制与 S3-02B 记录一致；MR 模板五要素需在 S3-09 正式提交时补齐。
3. 临时 baseline worktree 清理可复现（`git worktree remove %TEMP%\hotel-init02-baseline`），清理不影响已归档输出。
4. 本记录不替代 S3-09 的正式检查清单；S3-09 仍需复核依赖许可/漏洞、完整密钥与构建产物扫描。

## 证据文件

- `git-status.txt`、`git-diff-stat.txt`、`git-diff-check.txt`
- `dependency-tree-command.txt`、`dependency-tree-diff.txt`
- `secret-artifact-scan.txt`
