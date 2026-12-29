# INIT-04 测试与安全检查报告

- 日期：2026-12-29
- 对应任务：S4-10（D4-10）、S4-11 的部分回归证据
- 证据目录：`docs/engineering/evidence/INIT-04/`

## 1. 自动化测试

命令：`mvn -B -f backend/pom.xml clean package`

结果：BUILD SUCCESS（32 模块）；203 tests，0 failures，0 errors，0 skipped。

| 模块 | 用例数 | 说明 |
| --- | ---: | --- |
| ruoyi-common-core | 101 | 含新增 Trace 2、脱敏 2、RocketMQ Health 2、Outbox Publisher 3、Outbox Repository 3 |
| ruoyi-common-redis | 9 | 含新增 Redis Key 3、MQ 幂等 3；既有租户版本 3 |
| ruoyi-common-security | 2 | 既有 |
| ruoyi-auth | 34 | 既有回归 |
| ruoyi-gateway | 12 | 既有回归 |
| hotel-platform | 26 | 含既有 Outbox/授权处理与幂等适配回归 |
| hotel-merchant | 9 | 既有回归 |
| hotel-ops | 10 | 既有审计写入回归 |

日志：`docs/engineering/evidence/INIT-04/evidence/s4-11-full-clean-package.log`；汇总：`evidence/INIT-04/s4-11-test-summary.txt`。

## 2. 部署与基础设施验证

| 项目 | 命令/方法 | 结果 | 证据 |
| --- | --- | --- | --- |
| compose 语法与服务清单 | `docker compose -f deploy/local/docker-compose.yml config --quiet` / `config --services` | 通过；20 个服务 | `s4-03-compose-config-check.txt`、`s4-03-compose-services.txt` |
| 本地 12 个应用启动与重启 | 重新构建 jar 后逐个 `docker compose restart`，等待 60-75s | auth/gateway/system 与 9 个酒店服务全部 healthy | `s4-03-compose-ps.txt` |
| 9 个酒店服务健康 | `http://127.0.0.1:9301..9309/actuator/health` | 全部 UP；db、redis、rocketMQ、discovery 均 UP；Gateway 发现 12 个服务 | `s4-10-nine-services-health.txt` |
| 新数据卷 MySQL 初始化 | 独立临时容器/空数据卷加载 `deploy/local/init/mysql` 全部脚本 | 首次启动创建 11 个目标 schema、11 个专用账号；sys_user=2、ht_tenant=3 | `s4-04-fresh-volume-init.txt` |
| 已有数据卷重复启动 | 同一临时容器 stop/start | 健康恢复，sys_user=2、ht_tenant=3 数据保持一致；未影响主栈 | `s4-04-fresh-volume-init.txt` |

未执行全栈“清空主数据卷重建”：为避免破坏 INIT-03 验收数据，只对 MySQL 初始化路径使用独立临时数据卷验证；本地主栈已通过完整重启验证。

## 3. 安全与依赖检查

### 3.1 依赖漏洞（OSV）

- 基线：`e056b33`（INIT-03 分支基线，包含 S3-06 的 RocketMQ 依赖调整）；当前树：本报告对应 INIT-04 工作树。
- 方法：两个 worktree 分别执行 `mvn ... dependency:list -DoutputType=text -DoutputStyle=flat`，按 `group:artifact:version` 去重后用 OSV `querybatch` + `/v1/vulns` 查询，严重级取 GitHub advisory 的 `database_specific.severity`。
- 结果：baseline 349 个依赖包 / 94 命中行 / 86 个唯一公告；current 347 个依赖包 / 80 命中行 / 72 个唯一公告；**新增=0，移除/修复=14；新增 HIGH=0、CRITICAL=0**。
- 当前树既有公告按唯一公告统计：CRITICAL=14、HIGH=29、MODERATE=29（均为基线既有项，既有风险的后续升级另案管理，不冒充已修复）。
- 证据：`s4-12-osv-summary.txt`、`s4-12-dependency-osv.md`。

### 3.2 密钥与工作区检查

- 检查范围：本阶段暂存 diff 的新增行（排除 `docs/engineering/evidence/` 下记录扫描结果的证据文件本身）。
- 规则：私钥标记、`password/secret/token/api_key/access_key` 赋值、非占位符凭据赋值。
- 结果：仅命中 `.env.example` 的 `HOTEL_DB_PASSWORD=replace-with-...`、`HOTEL_NACOS_DB_PASSWORD=replace-with-...` 两个占位符；无真实密钥、无 `.env`、无私钥内容。证据：`s4-12-secret-scan.txt`。
- `git diff --cached --check` 结果见 `s4-12-git-diff-check.txt`；本阶段未修改 `docs/project-deliverables` 下已批准任务书/设计文件。

## 4. 回归与边界说明

- 既有 INIT-03 全量测试随本次 203 tests 全部通过；登录、租户上下文、审计等入口未修改行为。
- T3-06 的 6 个骨架服务仍无业务入口，按用户 m09147 已验收口径“当前无业务入口、后续补验”；本阶段只补公共机制与启动/健康/配置证据，不宣称 T3-06 业务全量通过。
- Nacos 鉴权关闭属于已登记的本地残余风险，不影响本次配置读取/发现验证，但生产前必须整改。
- Outbox 重试/死信处理：单元测试覆盖失败退避、幂等和重复消息；RocketMQ DLQ 人工处置为运维流程，不包含自动死信表/故障注入测试。

## 5. 自测结论

本阶段自动化、部署接入、账号权限、依赖安全与回归检查通过；存在上述已说明的本地残余风险与范围边界。B4-018 所需的提交、CI、PR 评审与最终验收在提审后补证。
