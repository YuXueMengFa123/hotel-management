# INIT-04 基础设施部署与配置说明

- 日期：2026-12-29（2026-12-30 复查更新）
- 对应任务：S4-03（D4-03）
- 本地编排：`deploy/local/docker-compose.yml`
- 环境模板：`deploy/local/.env.example`（真实 `.env` 不提交）

## 1. 服务清单

compose 共 20 个服务：9 个酒店服务 `hotel-platform`（9301）、`hotel-merchant`（9302）、`hotel-product`（9303）、`hotel-inventory`（9304）、`hotel-order`（9305）、`hotel-trade`（9306）、`hotel-member`（9307）、`hotel-message`（9308）、`hotel-ops`（9309）；基础与已有应用 `hotel-mysql`、`hotel-redis`、`hotel-nacos`、`hotel-rocketmq-namesrv`、`hotel-rocketmq-broker`、`hotel-auth`、`hotel-gateway`、`hotel-system`、`hotel-ui`；一次性初始化容器 `hotel-config-init`、`hotel-redis-init`（服务列表见 `evidence/INIT-04/s4-03-compose-services.txt`）。

## 2. 启动与验证步骤

```powershell
docker compose -f deploy/local/docker-compose.yml config --quiet
docker compose -f deploy/local/docker-compose.yml up -d --build
docker compose -f deploy/local/docker-compose.yml ps
```

- 端口：gateway 18080、auth 19200、system 19201、平台 9301、商户 9302、产品 9303、库存 9304、订单 9305、交易 9306、会员 9307、消息 9308、ops 9309、UI 8081。
- 9 个酒店服务启动后访问 `http://127.0.0.1:<port>/actuator/health`，端口健康检查均已配置 actuator；MySQL、Redis、Nacos、Auth、Gateway、System、UI 保留既有健康检查。
- 所有应用容器启动后约 60-75 秒完成 Nacos 注册与健康就绪；重启单个服务使用 `docker compose -f deploy/local/docker-compose.yml restart <service>`。
- 首次启动/重启验证结果：`evidence/INIT-04/s4-03-compose-ps.txt`、`s4-10-nine-services-health.txt`；本地重启后 9 个酒店服务全部 `UP`（db=UP、redis=UP、rocketMQ=UP、discovery=UP），gateway 发现 12 个服务。2026-12-30 整改批次后已重新构建并重启 9 个服务，均保持健康；`hotel-ops` 的 RocketMQ health 在补齐 `rocketmq.name-server` 后为 UP。

## 3. 配置与环境变量

- `.env.example` 新增 `HOTEL_DB_PASSWORD`、`HOTEL_NACOS_DB_PASSWORD`，用于服务账号与 Nacos 元数据库账号；真实密码仅在实际 `.env` 中维护。
- MySQL 初始化文件已纳入 Git 跟踪：`deploy/local/init/mysql/01-ry-config.sql`、`02-ry-cloud.sql`、`03-hotel-data.sql`、`99-create-app-accounts.sh`（`.gitignore` 中显式白名单，文件见 `deploy/local/init/mysql/`）。空数据卷初始化时由 MySQL entrypoint 自动执行 SQL 与账号脚本，创建 `ruoyi_system`、9 个 `hotel_*` 账号及 `hotel_nacos`；已有数据卷需要更新账号时由运维以 root 手工执行同一账号脚本。脚本幂等，授权按服务自有 schema 最小化（仅 DML），Nacos 仅授权 `ry-config`。执行后需重启应用使其使用新账号。2026-12-30 以已跟踪初始化文件从空卷验证 11 schema/11 账号，并在已有数据卷重复执行账号脚本，数据保持 3/3/3/0，见 `s4-04-clean-export-init.txt`。
- Nacos：配置源文件在 `deploy/local/nacos/configs/`，由 `hotel-config-init` 在容器启动时发布；`application-dev.yml` 为共享配置，9 个酒店服务通过各自 `bootstrap.yml` 的 `spring.config.import` 导入。修改配置源文件后需重新发布到 Nacos 并重启对应服务，否则 Nacos 中运行的仍是旧配置。`hotel-config-init` 在服务重启后重新发布配置不会删除应用配置。
- Nacos 鉴权：本地当前关闭（见基线差异报告残余风险），生产启用时必须同步改造配置导入、发布脚本和所有客户端凭据。

## 4. 回滚方式

1. 回滚代码：恢复本阶段提交前的 `04e1036`；保留 MySQL/Redis/RocketMQ/Nacos 卷数据。
2. 回滚配置：恢复 `application-dev.yml` 和 6 个新增骨架服务 Nacos 配置为原状态，或停止这些服务。
3. 回滚账号：专用账号为新建而非替换；紧急情况下可临时把 compose/应用配置中的用户名切回既有 root 变量，但必须在变更记录中登记临时风险并尽快恢复专用账号。
4. 数据：本阶段无业务表结构变更；`99-create-app-accounts.sh` 仅创建账号与授权，可删除对应账号回滚（保留服务数据）。
