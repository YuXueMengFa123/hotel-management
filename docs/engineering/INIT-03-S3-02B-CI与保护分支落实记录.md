# INIT-03 S3-02B CI 与保护分支落实记录

| 属性 | 内容 |
|---|---|
| 步骤 | S3-02B CI 与保护分支落实（DevOps/项目负责人） |
| 日期 | 2026-12-25 |
| 授权 | 项目负责人会话指令：「授权你承担 DevOps 角色并采用 GitHub Actions」 |
| 依据 | INIT-03 实施任务书 V1.2.1 §4、§6（S3-02B）、§10；工程基线说明书 V1.1 §17（PRE-004、PRE-008） |
| 结论 | **部分完成**：GitHub Actions 后端 CI 已落地并实际运行成功；**保护分支与评审规则尚未设置（当前 Git 凭据调用 Branch Protection API 返回 403）** |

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

另：仅含 CI 配置的初始运行 `51747626583` 也已完成且 `success`，证明流水线本身可执行。

## 2. 保护分支与评审规则

### 2.1 本次核验结果

- `GET /repos/.../branches/main` 显示 `protected=false`；`main`、`develop` 均未受保护。
- 对 `main` 和 `develop` 提交分支保护配置（PUT `/branches/{branch}/protection`）时，GitHub API 均返回 **403 Forbidden**；当前 Git 登录凭据没有仓库 Administration 写权限（仓库用户权限为 admin，但所用 token 权限不足）。
- 2026-12-25 项目负责人另提供的细粒度 GitHub PAT 再次调用同一 API，仍返回 **403 Forbidden**；分支保护未设置成功。该凭据已在会话中暴露，已建议立即撤销/轮换；执行者未将任何 token 写入仓库或日志。
- 因此**保护分支和代码评审规则未落实**。S3-02B 未完成，S3-10 最终合并验收仍被该条件阻断（V1.2.1 §6、§10）。

### 2.2 待项目负责人完成的配置

请在 GitHub 仓库 `Settings → Branches` 为 `main` 和 `develop` 设置（或为本机 Git 登录凭据授予仓库 Administration 写权限后由执行者重试）：

1. Require a pull request before merging；
2. Required approvals：1；Dismiss stale pull request approvals；Require conversation resolution（可选但建议）；
3. Require status checks to pass before merging，必需检查名：`backend-ci`，并要求分支为最新；
4. Do not allow force pushes / deletions；
5. Do not allow bypassing the above settings（`enforce_admins=true`）；
6. 当前仓库仅有 1 个协作者（`YuXueMengFa123`），若严格执行 1 人批准，PR 作者无法自审。请二选一：
   - 增加第二位具备写权限的评审人；或
   - 在“Allow specified actors to bypass required pull requests”中加入项目负责人（仅复核要求可绕过，CI 仍必须通过），并在项目记录中注明该 solo-maintainer 例外。

> 执行者未使用任何绕过手段；当前分支推送与 CI 运行不影响 `main`/`develop` 保护状态。

## 3. 结论与后续

- **CI：已落实并运行成功**；证据见 §1。
- **保护分支/评审规则：未落实**；待项目负责人在 GitHub Web UI 设置，或补齐凭据权限后重试。
- **S3-02B：部分完成，不判定通过**；在其完成前不得进入 S3-10 最终合并验收。
- 后续 CI 扩展：前端构建（待固定锁文件/包管理器）、依赖/密钥/漏洞扫描与静态分析工具选型按 S3-06/S3-09 的任务与评审要求推进；本记录不将 `git diff --check` 声称为完整静态分析。
