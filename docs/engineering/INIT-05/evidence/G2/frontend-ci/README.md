# INIT-05 G2 frontend-ci 远端证据

> 归档日期：2026-12-31（Asia/Shanghai）｜分支：`feature/init-05-platform-base`｜提交：`a67964b00d116e55e47f03f64c30b105baf9dfd0`｜运行：`52914857998`

本目录是 `frontend-ci` 在真实 GitHub Actions 上首次成功运行的只读证据归档，用于关闭 G0-ISS-04。原始日志与产物均按下载内容保存，未做改写；目录中的日志/产物解压副本仅用于长期留证，不替代 GitHub 发布渠道的保留策略。

仓库根 `.gitattributes` 对 `docs/engineering/INIT-05/evidence/**` 设置 `-text`，避免 Windows 检出的 CRLF 转换改变原始证据字节与 SHA-256。

## 1. 运行结论

| 字段 | 值 |
| --- | --- |
| 工作流 | `frontend-ci` |
| 触发事件 | `push`（`a67964b`，`feature/init-05-platform-base`） |
| run id / run number / attempt | `52914857998` / `1` / `1` |
| 运行 URL | https://github.com/YuXueMengFa123/hotel-management/actions/runs/52914857998 |
| 运行状态 / 结论 | `completed` / **`success`** |
| 创建时间（UTC） | 2026-12-31T06:19:06Z |
| Job 开始/完成（UTC） | 2026-12-31T06:19:14Z / 2026-12-31T06:19:51Z |
| Job id | `163820788965` |
| Job URL | https://github.com/YuXueMengFa123/hotel-management/actions/runs/52914857998/job/163820788965 |
| 退出码证据 | workflow `conclusion=success`；job `conclusion=success`；全部 15 个步骤（含 post steps）`conclusion=success`，按 GitHub Actions 语义对应退出码 0；日志未另行打印显式 `exit code` |

## 2. 步骤与日志

Job 步骤全部成功：`Set up job` → `Checkout` → `Setup Node.js 22` → `Install frontend dependencies` → `Build frontend for production` → `Verify frontend dist index` → `Upload frontend logs and dist` → post steps → `Complete job`。

- [workflow-summary.json](workflow-summary.json)：运行、Job、15 个步骤及各自 conclusion 的机读摘要。
- [logs/](logs/)：GitHub Actions 运行日志 ZIP（`frontend-ci-logs.zip`）的逐文件解压，共 12 个文本文件；ZIP 副本 SHA-256 `a64b1c7e94ceb90a097cdf43cdbc01481fca687a731e6b3c95cae896c59130be`。入口文件 [0_frontend-ci.txt](logs/0_frontend-ci.txt)；关键步骤日志 [4_Install frontend dependencies.txt](logs/frontend-ci/4_Install%20frontend%20dependencies.txt)、[5_Build frontend for production.txt](logs/frontend-ci/5_Build%20frontend%20for%20production.txt)、[6_Verify frontend dist index.txt](logs/frontend-ci/6_Verify%20frontend%20dist%20index.txt)、[7_Upload frontend logs and dist.txt](logs/frontend-ci/7_Upload%20frontend%20logs%20and%20dist.txt)。
- 实际命令（G1-08 §3.1）：`npm --prefix frontend ci`；`npm --prefix frontend run build:prod`；`test -s frontend/dist/index.html`。安装步骤日志显示 `added 543 packages, and audited 544 packages in 12s`（含 20 条 vulnerabilities 提示，不影响退出码）；构建日志显示 `vite v6.4.6`、`✓ built in 14.17s`（仅非致命注释/压缩提示）；校验步骤输出 `frontend dist index verified: 5394 bytes`。

## 3. 产物与摘要

| 字段 | 值 |
| --- | --- |
| Artifact 名称 / id | `frontend-ci-artifacts` / `18308792862` |
| API 大小 / digest | 1,988,534 字节 / `sha256:37f45fc6113fc97a300d095d2e21975ffab11a601cc8a1eec16784d4f166666e` |
| 下载 ZIP SHA-256 | `37f45fc6113fc97a300d095d2e21975ffab11a601cc8a1eec16784d4f166666e`（与 API digest 一致） |
| 解压文件数 / 总字节 | 185 个 / 4,282,934 字节 |
| `frontend/dist/index.html` | 5,394 字节；SHA-256 `5e21127e026686ceca28f7db8f88c8f12bab85f31191b476190f5566e298aaed` |
| `build-logs/frontend-ci-build.log` | 33,364 字节；SHA-256 `e35cb6f867c8ffb2ec8a13887a54ea8469a4c4ba30e78b33d4d13be87e757392` |
| `build-logs/frontend-ci-install.log` | 1,209 字节；SHA-256 `3335191461321507e4102fbc96171bd8e691d45da40324773000158e3d75e9f6` |

- [artifact-summary.json](artifact-summary.json)：Artifact id、大小、完整 ZIP 摘要、解压文件数、入口/构建/安装日志摘要的机读记录。
- [artifact-files.sha256](artifact-files.sha256)：185 个产物文件的逐文件 SHA-256/字节数清单，可据此复核解压内容（不提交大体积二进制 dist；按需用原文与清单核对）。
- 归档的产物内容：[artifact/frontend/dist/index.html](artifact/frontend/dist/index.html)、[artifact/build-logs/frontend-ci-build.log](artifact/build-logs/frontend-ci-build.log)、[artifact/build-logs/frontend-ci-install.log](artifact/build-logs/frontend-ci-install.log)。

## 4. 与本地校验的关系

G2 记录 §4 的本地校验（Windows、Node v22.15.1、541 packages、`index.html` 5,422 字节/SHA-256 `dae16bb3…`）仅作补充；远端 Ubuntu runner 安装 543 packages、`index.html` 5,394 字节/SHA-256 `5e21127e…`，差异来自运行环境/平台可选依赖，不影响远端真实成功结论。G0-ISS-04 的关闭依据是上述远端 `frontend-ci` 运行和归档证据，不以本地结果替代。

## 5. 边界

本证据只证明 G2-FE-CI 的前端安装、生产构建与产物上传工作流通过，不代表前端功能验收、S5-11 回归、S5-14 验收或 G3 通过。关闭登记见 [G2 进度与证据索引](../../../G2-进度与证据索引.md) §5；同次 push 触发的 `backend-ci` 静态空白检查失败另见 [backend-ci 证据目录](../backend-ci/README.md) 与 G2 记录 §6。
