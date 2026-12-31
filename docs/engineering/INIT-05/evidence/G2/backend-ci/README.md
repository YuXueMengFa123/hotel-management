# INIT-05 G2 backend-ci 失败记录与 G2-ISS-01 关闭说明

> 归档日期：2026-12-31（Asia/Shanghai）｜分支：`feature/init-05-platform-base`｜提交：`a67964b00d116e55e47f03f64c30b105baf9dfd0`｜运行：`52914857946`

本目录记录 `frontend-ci` 同次 push 自动触发的既有 `backend-ci` 失败现场，用于状态透明和后续处置，不用于关闭 G0-ISS-04。`backend-ci` 的触发是既有 `backend-ci.yml` 对 `feature/**` 的规则，本分支未修改该工作流。

## 1. 运行结论

| 字段 | 值 |
| --- | --- |
| 工作流 | `backend-ci` |
| run id / run number / attempt | `52914857946` / `61` / `1` |
| 运行 URL | https://github.com/YuXueMengFa123/hotel-management/actions/runs/52914857946 |
| 状态 / 结论 | `completed` / **`failure`** |
| 创建/更新时间（UTC） | 2026-12-31T06:19:06Z / 2026-12-31T06:19:24Z |
| Job id / 结论 | `163820788822` / `failure` |
| 失败步骤 | `4 Static whitespace check (git diff --check)`，退出码 2 |
| 后续步骤 | `5 Maven validate`、`6 Maven clean package`、`7 Maven test`、`8 Verify nine service jars` 均 `completed/skipped` |

## 2. 失败原因（已核实）

- 工作流在 Step 4 执行 `git diff --check "$(git merge-base HEAD origin/main)" HEAD`，基线为 `merge-base=a9e2cd25573981260097396677b18c42b50b9205`（INIT-03 合并提交）；该 diff 包含 G0 阶段提交 `c8f353f` 加入的原始证据日志。
- 远端日志共报告 **550 处 `trailing whitespace`**：`docs/engineering/INIT-05/evidence/S5-01/frontend-baseline.log` 1 处、`docs/engineering/INIT-05/evidence/S5-01/maven-baseline.log` 549 处；原始日志中的空白行/行尾空格被 `git diff --check` 视为空白错误。
- 本地对同一 merge-base 执行 `git diff --check "$mb" HEAD` 同样得到 550 处；`a67964b`（G2 前端 CI 改动）未修改上述日志，也未修改 `backend-ci.yml`。因此失败源于 G0 已提交的原始证据日志与既有全分支 diff 空白检查规则的冲突，不是前端 CI 工作流或本次 G2 代码造成；后续 Maven 步骤未执行。

## 3. 归档文件

- [workflow-summary.json](workflow-summary.json)：run、job、各步骤状态/conclusion 摘要。
- [4_static-whitespace-check.log](4_static-whitespace-check.log)：失败步骤完整日志（退出码 2，含 550 处定位）。

## 4. 处置状态

- 首次失败后登记为 **G2-ISS-01（OPEN）**：既有 `backend-ci` 对原始证据日志的空白检查误报；不阻断 G0-ISS-04 的前端 CI 闭环。
- **修复（提交 `433b44d`）**：根 `.gitattributes` 将 `docs/engineering/INIT-05/evidence/**` 设为 `-text -diff`，原始日志/产物不再进入文本 diff 与 `git diff --check` 空白检查；`evidence/**/README.md` 保留 `diff`，仍可文本审阅。**未改动任何证据文件字节、SHA-256 或 `backend-ci.yml`**；普通源码/文档的空白检查保持不变。
- **远端复验通过（G2-ISS-01 CLOSED）**：修复提交 push 触发的 `backend-ci` run `52917377140`（job `163829059812`）为 `completed/success`，URL https://github.com/YuXueMengFa123/hotel-management/actions/runs/52917377140 ；静态空白检查、Maven validate、clean package、test、Verify nine service jars、上传构建日志与工件全部 success；同提交触发的 `frontend-ci` run `52917377137` 也为 `success`。
- 本目录保留首次失败现场用于透明追溯，不删除或改写；本次无需改证据哈希或放宽到普通代码的检查规则。完整关闭记录见 [G2 进度与证据索引](../../../G2-进度与证据索引.md) §6。
