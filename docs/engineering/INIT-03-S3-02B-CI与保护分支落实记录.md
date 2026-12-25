# INIT-03 S3-02B CI 与保护分支落实记录

| 属性 | 内容 |
|---|---|
| 步骤 | S3-02B CI 与保护分支落实（DevOps/项目负责人） |
| 日期 | 2026-12-25 |
| 授权 | 项目负责人会话指令：「授权你承担 DevOps 角色并采用 GitHub Actions」 |
| 依据 | INIT-03 实施任务书 V1.2.1 §4、§6（S3-02B）、§10；工程基线说明书 V1.1 §17（PRE-004、PRE-008） |
| 结论 | **完成（单人维护评审限制见 §2.2）**：GitHub Actions 后端 CI 已运行成功；`main`、`develop` 已设置保护分支，要求 `backend-ci` 严格通过、PR、会话解决、禁止强推/删除并强制管理员；必需批准数为 0 |

## 1. CI 流水线

配置文件：`.github/workflows/backend-ci.yml`。

| 项 | 配置 |
|---|---|
| 触发 | `pull_request`（main、develop）、`push`（main、develop、feature/**、fix/**）、手动 `workflow_dispatch` |
| Runner | `ubuntu-latest` |
| Java | Temurin 17（与 POM 编译目标一致） |
| Maven 缓存 | `actions/setup-java@v4` 的 Maven cache |
| 命令 | `mvn -B -f backend/pom.xml -DskipTests validate`；`mvn -B -f backend/pom.xml clean package`；`mvn -B -f backend/pom.xml test`（三条分别执行并留日志） |
| 静态检查 | `git diff --check`（空白/冲突标记；当前仓库未配置 Checkstyle/SpotBugs 等静态分析工具，依赖/密钥/漏洞扫描按 S3-09 执行） |
| 制品归档 | 上传 `build-logs/*.log` 与九个 `hotel-*-1.0.0-SNAPSHOT.jar`（artifact：`backend-ci-artifacts`，保留 14 天） |
| 服务制品核验 | 检查九个可执行服务 JAR 存在 |
| 并发 | 同 ref 的旧运行自动取消 |

### 1.1 实际运行证据

| 项 | 内容 |
|---|---|
| 运行 | GitHub Actions run `51748447352`（`success`），URL：https://github.com/YuXueMengFa123/hotel-management/actions/runs/51748447352 |
| 提交 | `7b05605f368288087c6fac481c65e8dfa2c39ff7`（实现租户上下文基础组件后） |
| 作业/检查名 | `backend-ci`（GitHub check-run 名称同为 `backend-ci`） |
| 时间 | 2026-12-25 15:35:32—15:37:41（+08:00） |
| 结果 | 所有步骤 `success`：Checkout、Java 17、静态检查、Maven validate、Maven clean package、Maven test、九服务 JAR 核验、制品上传 |
| 测试摘要（CI 日志） | common-core：`HotelContextTokenTest` 9 + `TenantContextHolderTest` 2 = 11；common-security：`TokenServiceTenantClaimsTest` 2；共 13 个测试，0 失败/0 错误/0 跳过（package 与 test 两次执行） |
| 服务制品 | `service jars: 9` |
| 日志 | GitHub Actions 运行日志；本记录的测试摘要与日志中的 `Tests run:` / `BUILD SUCCESS` / `service jars: 9` 一致 |

另：仅含 CI 配置的初始运行 `51747626583` 与最终文档提交运行 `51749334530` 也均 `success`，证明流水线可执行。

## 2. 保护分支与评审规则

### 2.1 已设置的配置（2026-12-25，经 GitHub API 设置并复核）

| 项 | `main` | `develop` |
|---|---|---|
| 受保护 | `protected=true` | `protected=true` |
| 必需状态检查 | `backend-ci`，`strict=true`（分支需为最新） | 同 |
| 要求 PR | 是（`required_pull_request_reviews` 已启用） | 同 |
| 必需批准数 | 0 | 0 |
| Dismiss stale reviews | true | true |
| 强制管理员 | `enforce_admins=true` | 同 |
| 会话解决 | `required_conversation_resolution=true` | 同 |
| Force push / 删除 | 均禁止 | 同 |
| 推送限制（restrictions） | null（个人仓库不支持 users/teams restrictions） | 同 |

### 2.2 单人维护评审限制

- 仓库当前只有 1 个协作者（`YuXueMengFa123`）。GitHub 个人仓库不支持通过 API 为 Required reviews 配置 users/teams bypass 或推送限制（尝试设置 `required_approving_review_count=1` 加 bypass/限制时返回 422，提示仅组织仓库支持 users/team restrictions）。
- 当前 `required_approving_review_count=0`；但 PR 是必需的，`backend-ci` 状态检查、会话解决和禁止强推/删除均为强制。项目负责人对每次合并请求在会话/PR 中评审，评审结论与 MR 五要素留档；**这不是独立第二人审批**。
- 后续新增第二位具备写权限的协作者后，应将 `required_approving_review_count` 提升为 1，并复核评审记录；在此之前不得将 `main`/`develop` 描述为已具备独立双人评审。
- 过程说明：2026-12-25 早期设置曾因凭据权限返回 403、因个人仓库限制返回 422；已用更新后的凭据完成当前配置。执行者未将任何 token 或密钥写入仓库、日志或文档。

## 3. 结论与后续

- **CI：已落实并运行成功**；证据见 §1。
- **保护分支：已落实**；`main`、`develop` 的必需检查、PR、会话解决、禁止强推/删除和强制管理员配置已复核。评审批准数受单人维护限制为 0，按 §2.2 留档。
- **S3-02B：完成（含单人维护限制）**；S3-10 最终合并验收仍需按任务书提交完整 MR/CI/评审证据，并由项目负责人判定。
- 后续 CI 扩展：前端构建（待固定锁文件/包管理器）、依赖/密钥/漏洞扫描与静态分析工具选型按 S3-06/S3-09 的任务与评审要求推进；本记录不将 `git diff --check` 声称为完整静态分析。
