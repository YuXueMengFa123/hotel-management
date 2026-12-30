# INIT-04 数据库账号与权限说明

- 日期：2026-12-29（2026-12-30 复查更新）
- 对应任务：S4-04（D4-04）
- 验证证据：`docs/engineering/evidence/INIT-04/s4-04-db-accounts.txt`、`s4-04-clean-export-init.txt`、`s4-04-fresh-volume-init.txt`

## 1. 账号与权限矩阵

| 账号 | 使用方 | 授权范围 | 验证 |
| --- | --- | --- | --- |
| `root` | 本地初始化/运维 | 超级权限；不写入应用配置 | 仅初始化与排查使用 |
| `ruoyi_system` | `hotel-system` | 仅 `ry-cloud`（31 张系统表） | 自有库可读，跨库探针 denied |
| `hotel_platform` | `hotel-platform` | 仅 `hotel_platform`（8 张表） | 同上 |
| `hotel_merchant` | `hotel-merchant` | 仅 `hotel_merchant`（6 张表） | 同上 |
| `hotel_product` | `hotel-product` | 仅 `hotel_product`（11 张表） | 同上 |
| `hotel_inventory` | `hotel-inventory` | 仅 `hotel_inventory`（9 张表） | 同上 |
| `hotel_order` | `hotel-order` | 仅 `hotel_order`（16 张表） | 同上 |
| `hotel_trade` | `hotel-trade` | 仅 `hotel_trade`（13 张表） | 同上 |
| `hotel_member` | `hotel-member` | 仅 `hotel_member`（9 张表） | 同上 |
| `hotel_message` | `hotel-message` | 仅 `hotel_message`（6 张表） | 同上 |
| `hotel_ops` | `hotel-ops` | 仅 `hotel_ops`（4 张表） | 同上 |
| `hotel_nacos` | Nacos 服务端 | 仅 `ry-config` 元数据库 | `config_info` 可读 |

各服务当前连接账号已在 MySQL `processlist` 中核验：9 个酒店服务、hotel-system、hotel-nacos 均使用上表对应账号；`auth`、`gateway` 不直接连接业务数据库。

## 2. 初始化方式

- 脚本：`deploy/local/init/mysql/99-create-app-accounts.sh`（已纳入 Git 跟踪，与 `01-ry-config.sql`、`02-ry-cloud.sql`、`03-hotel-data.sql` 一起位于 `deploy/local/init/mysql/`；`.gitignore` 已显式放行这 4 个文件）。
- 输入：`MYSQL_ROOT_PASSWORD`（仅容器内本地 root 初始化）、`HOTEL_DB_PASSWORD`、`HOTEL_NACOS_DB_PASSWORD`。
- 方式：幂等 `CREATE USER IF NOT EXISTS` + `ALTER USER`（同步密码）+ `GRANT`；每个应用账号仅授自有 schema 的 `SELECT/INSERT/UPDATE/DELETE`（DML，不含 DDL/GRANT），Nacos 只授元数据库权限。
- 首次启用顺序：MySQL 启动 → 执行账号脚本（空卷由 entrypoint 自动执行；已有卷由运维执行同一脚本）→ 发布新 Nacos/应用配置 → 重启应用验证。

## 3. 未变更项

- 未修改任何业务表结构；`ht_business_audit_log.tenant_id` 可空变更属于 INIT-03 已批准迁移，迁移文件为 `database/migration/20261228_audit_log_tenant_nullable.sql`。
- 未把密码、连接串密钥写入仓库或 Nacos 仓库配置文件；仓库仅保留环境变量占位符。
- 新数据卷初始化与已有数据卷重复启动已在独立临时 MySQL 容器验证：2026-12-29 首次启动创建 11 个目标 schema 与 11 个专用账号，`sys_user=2`、`ht_tenant=3`，证据 `s4-04-fresh-volume-init.txt`；2026-12-30 用已跟踪 init 目录从空卷再次验证（11 schema/11 账号，`sys_user=2`、数据 3/3/3/0），在同一已有数据卷重复执行账号脚本 exit 0、停止/启动容器后数据仍为 3/3/3/0，证据 `s4-04-clean-export-init.txt`（未触碰主栈数据）。

## 4. 残余风险

- 本地 `.env` 仍包含本地开发口令，已被 `.gitignore` 排除；不进入提交或日志。
- 生产环境需要凭证管理系统与轮换策略，本任务书不包含。
