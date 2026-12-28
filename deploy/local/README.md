# 本地 Docker Desktop 开发栈

本目录用于把酒店平台当前验证链路全部运行在本机 Docker Desktop 中：

- 中间件：MySQL 8、Redis 7、Nacos 3.0.2
- 应用：`ruoyi-gateway`、`ruoyi-auth`、`ruoyi-system`、`hotel-platform`
- 前端：`frontend/`（Node 22 构建，Nginx 提供静态页面并代理 `/prod-api/` 到网关）
- Compose 项目名：`hotel-dev`；容器名统一以 `hotel-` 开头，不修改本机已有的 `gm-dev` 栈

这是本地开发/验证环境，不是生产部署方案。密钥、数据库初始化数据、Nacos 本地鉴权值均不提交。

## 文件说明

| 文件 | 用途 |
|---|---|
| [docker-compose.yml](docker-compose.yml) | 中间件、四个后端应用与前端容器的编排 |
| [.env.example](.env.example) | 本地变量模板；复制为 `.env` 后填写 |
| [nacos/application.properties](nacos/application.properties) | Nacos 3.0.2 单机 + MySQL 配置 |
| [nacos/configs](nacos/configs) | 发布到 Nacos `public` 命名空间的 5 份 dev 配置 |
| [nacos/publish-configs.sh](nacos/publish-configs.sh) | 由 `hotel-config-init` 一次性容器执行配置发布 |
| `init/mysql/` | 首次启动 MySQL 时导入的 SQL；本地生成，已被 `.gitignore` 忽略 |

`.env` 和 `init/mysql/*.sql` 不入库。首次换机器时，需要先准备好数据库导出文件和本地密钥，或使用已有初始化数据。

## 前置条件

1. Docker Desktop 已启动，当前上下文为 Docker Personal 的 Linux 容器。
2. 四个后端应用 jar 已构建并可读：

   ```text
   backend/ruoyi-gateway/target/ruoyi-gateway.jar
   backend/ruoyi-auth/target/ruoyi-auth.jar
   backend/ruoyi-modules/ruoyi-system/target/ruoyi-modules-system.jar
   backend/hotel-services/hotel-platform/target/hotel-platform-1.0.0-SNAPSHOT.jar
   ```

   后端 Compose 不负责编译；它只把上述 jar 以只读方式挂载进容器。代码变更后需重新 `package`，再重建对应容器。前端由 Compose 在构建 `hotel-ui` 镜像时执行 `npm ci` 和 `npm run build:prod`，源码变更后需重新构建该镜像。S3-06 已固定 npm 并提交 `frontend/package-lock.json`（含 Linux 可选依赖）；`frontend/.gitignore` 不再忽略该文件，Dockerfile 使用 `npm ci`。

3. 已准备 `deploy/local/.env`（从 `.env.example` 复制并填写）：

   - `MYSQL_ROOT_PASSWORD`：MySQL root 密码；
   - `GM_DB_PASSWORD`：与上项相同，会注入 Nacos、`ruoyi-system`、`hotel-platform` 数据源；
   - `NACOS_AUTH_TOKEN`：Nacos 镜像要求提供的 base64 token（即使本地关闭鉴权也需要）；
   - `NACOS_AUTH_IDENTITY_KEY` / `NACOS_AUTH_IDENTITY_VALUE`；
   - `JWT_SECRET`：用户 JWT 签名密钥；
   - `AUTH_PRIVATE_KEY` / `GATEWAY_PRIVATE_KEY` / `PLATFORM_PRIVATE_KEY`：base64 PKCS#8 Ed25519 私钥；认证、网关、平台签发的内部上下文/事件公钥必须与 [nacos/configs/hotel-platform-dev.yml](nacos/configs/hotel-platform-dev.yml) 中 `trusted-keys` 一致（平台私钥用于事件签发，公钥也须注册到可信键列表）。

4. `deploy/local/init/mysql/` 下有首次初始化文件：

   - `01-ry-config.sql`：由仓库 `backend/sql/ry_config_20260818.sql` 原样复制，初始化 Nacos `ry-config` 库；
   - `02-ry-cloud.sql`：建库语句 + 仓库 `backend/sql/ry_20261117.sql` + 仓库 `backend/sql/quartz.sql`，仅包含本项目系统表和基础数据（`ry_seata_20210128.sql` 当前无 Seata 服务，未使用）；
   - `03-hotel-data.sql`：DB V1.3 酒店库及本地合成测试数据。

这些 SQL 只在 MySQL 数据卷为空时执行；已有数据卷不会重复导入。

## 启动、停止与重建

从仓库根目录执行：

```powershell
docker compose -f deploy/local/docker-compose.yml --env-file deploy/local/.env up -d
```

检查状态：

```powershell
docker ps --filter name=hotel- --format "table {{.Names}}\t{{.Status}}\t{{.Ports}}"
docker compose -f deploy/local/docker-compose.yml --env-file deploy/local/.env ps
```

正常应看到 MySQL、Redis、Nacos、gateway、auth、system、platform、ui 均为 healthy；`hotel-config-init` 和 `hotel-redis-init` 为 Exited (0)。首次构建前端镜像需要下载 npm 依赖，耗时取决于网络。

停止但保留数据卷：

```powershell
docker compose -f deploy/local/docker-compose.yml --env-file deploy/local/.env down
```

清空数据库和 Redis 数据后重新初始化（破坏性操作）：

```powershell
docker compose -f deploy/local/docker-compose.yml --env-file deploy/local/.env down -v
docker compose -f deploy/local/docker-compose.yml --env-file deploy/local/.env up -d
```

修改了 Nacos 配置后，可强制重新发布，并重建需要读取新配置的应用：

```powershell
docker compose -f deploy/local/docker-compose.yml --env-file deploy/local/.env up -d --force-recreate hotel-config-init
docker compose -f deploy/local/docker-compose.yml --env-file deploy/local/.env up -d --force-recreate hotel-auth hotel-system hotel-platform hotel-gateway
```

仅修改 Nacos 配置不会自动刷新已经启动的 Spring 应用；需要重建相应容器。Nacos 配置发布与 Redis 初始化只在容器启动时执行一次。

## 端口与访问

| 组件 | 宿主访问地址 | 说明 |
|---|---|---|
| MySQL | `127.0.0.1:13308` → 容器 `3306` | 本机 `MySQL80`/端口 3308 仍可能被宿主服务占用，所以使用 13308 |
| Redis | `127.0.0.1:16379` → 容器 `6379` | 本机 Redis 服务仍占用 6379，所以使用 16379 |
| Nacos Server API | `http://127.0.0.1:8848/nacos`、gRPC `9848` | 本地关闭鉴权；Server API 使用 8848 端口 |
| Nacos Console | `http://127.0.0.1:8849/` | Nacos 3.x 控制台独立端口；默认无 `/nacos` 前缀 |
| 网关 | `http://127.0.0.1:18080` | 酒店栈统一入口；避免与 `gm-app` 的 `8080` 冲突 |
| 认证服务 | `http://127.0.0.1:19200` | 直连验证用；避免与 `gm-app` 的 `9200` 冲突 |
| 系统服务 | `http://127.0.0.1:19201` | 直连验证用；避免与 `gm-app` 的 `9201` 冲突 |
| 平台服务 | `http://127.0.0.1:9301` | 直连验证用 |
| 前端 | `http://127.0.0.1:8081` | Nginx 托管生产构建；`/prod-api/` 反向代理到网关；避免与 `gm-app` 的 `80` 和 `8080` 冲突 |

所有宿主端口只绑定 `127.0.0.1`。Nacos 健康检查使用 `http://127.0.0.1:8848/nacos/v1/ns/operator/metrics`。Nacos 3.x 的控制台与 Server API 使用不同端口；本地控制台映射到宿主 `8849`（容器内 `8080`），不要访问 `http://127.0.0.1:8848/nacos` 作为控制台地址。

`hotel-platform` 的 Nacos 地址通过 `NACOS_SERVER_ADDR=hotel-nacos:8848` 注入；gateway/auth/system 通过 `-Dspring.cloud.nacos.config.server-addr`、`-Dspring.cloud.nacos.discovery.server-addr` 注入。应用容器内访问中间件一律使用 `hotel-mysql`、`hotel-redis`、`hotel-nacos` 服务名，不依赖宿主端口。

Nacos 配置由 `hotel-config-init` 发布到 `public` 命名空间，内容位于 [nacos/configs](nacos/configs)。Nacos 使用 MySQL `ry-config` 库；不需要导入旧的 Nacos 数据卷。

## 验证

启动后可用网关验证：

```powershell
# 1) 无租户上下文登录
$login = Invoke-RestMethod -Method Post -Uri http://127.0.0.1:18080/auth/login `
  -ContentType 'application/json' `
  -Body (@{ username = 'admin'; password = '<本地种子密码>' } | ConvertTo-Json)

# 2) 指定租户/成员登录（示例为本地合成数据 1001/2001）
$tenantLogin = Invoke-RestMethod -Method Post -Uri http://127.0.0.1:18080/auth/login `
  -ContentType 'application/json' `
  -Body (@{ username = 'admin'; password = '<本地种子密码>'; tenantId = 1001; membershipId = 2001 } | ConvertTo-Json)

$tenantLogin.data.access_token
```

前端可从 `http://127.0.0.1:8081/` 访问；静态资源与登录页由 Nginx 提供，页面内 `/prod-api/` 请求经 Nginx 转发到 `hotel-gateway:8080`。可先打开页面确认 `index.html` 与静态资源返回 200，再用登录接口确认反向代理：

```powershell
# 经 Nginx 代理登录
$uiLogin = Invoke-RestMethod -Method Post -Uri http://127.0.0.1:8081/prod-api/auth/login `
  -ContentType 'application/json' `
  -Body (@{ username = 'admin'; password = '<本地种子密码>'; tenantId = 1001; membershipId = 2001 } | ConvertTo-Json)
$uiLogin.code
```

当前已验证：

- 四个后端应用、前端与三个中间件全部在 Docker 中运行且健康；
- 无租户登录返回可用租户列表，多成员不预选；
- 指定 `1001/2001` 登录成功；`1003/2003` 被拒绝（用户不属于该成员关系）；
- 切换 `1001/2001 → 1002/2002` 成功，旧 Token 再访问被拒绝，业务码 `401 登录状态已过期`；
- 网关向平台内部接口传递签名上下文时，平台返回业务码 `403 仅允许服务身份调用`（用户身份不能调用 SERVICE-only 接口）；
- 手工更新 Redis 版本键后请求被拒绝，业务码 `401 租户授权状态已变化，请重新登录或切换租户`，恢复版本后重新可用。

验证证据和当前 INIT-03 状态见 [INIT-03 实施状态与下一步-2026-12-28](../../docs/engineering/INIT-03-实施状态与下一步-2026-12-28.md)。

## 本机限制与注意事项

- 宿主 Windows 服务 `MySQL80`（3306）和 `Redis`（6379）在本会话中无法停止（当前会话不是提升权限会话），所以 Docker 栈将 MySQL/Redis 暴露到 13308/16379。应用容器之间通过 Docker 网络使用 3306/6379，不依赖宿主这两个服务。
- 本机旧宿主 Java 进程和旧 Nacos 进程已停止；酒店栈发布到宿主 `8081`（前端）、`18080`（网关）、`19200`（认证）、`19201`（系统）、`9301`（平台）、`8848/8849/9848`（Nacos）；`80`、`8080`、`9200`、`9201` 留给 `gm-app`，两套栈可同时运行。
- Nacos Console 已与 Server 合并启动：Server 使用 `8848`，Console 使用容器内 `8080` 并映射到宿主 `8849`。
- 本机初始数据包含合成租户/成员/角色；不是生产数据。迁移或提交前必须继续使用 `.gitignore` 逻辑，不得把 `.env`、`init/mysql/*.sql`、私钥或真实凭据纳入版本库。
- 目前只启动了 INIT-03 验证链路的四个后端应用和前端；其他 RuoYi 服务（gen/job/file/monitor 等）不在本 Compose 中，九服务完整端到端运行仍未覆盖。
