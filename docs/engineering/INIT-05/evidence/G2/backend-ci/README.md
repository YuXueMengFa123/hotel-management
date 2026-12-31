# INIT-05 G2 同次 push 的 backend-ci 失败记录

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

- 登记为 **G2-ISS-01（OPEN）**：既有 `backend-ci` 对原始证据日志的空白检查误报；不阻断 G0-ISS-04 的前端 CI 闭环，但需在 G3/合并前明确处置（例如经批准让空白检查排除 `docs/engineering/INIT-05/evidence/**` 原始日志，或按证据变更流程规范日志并同步哈希/批准记录）。本次不为追求绿而擅自改动 G0 证据哈希或既有 `backend-ci.yml`。
- 后续处置与复验记录写入 [G2 进度与证据索引](../../../G2-进度与证据索引.md)。
