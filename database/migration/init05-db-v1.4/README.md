# INIT-05 DB V1.4 迁移脚本说明

> 目标：在 DB V1.3 基线上实施已批准的 G1-09 §2 DB V1.4 增量（`hotel_platform` / `hotel_merchant` 的列、生成列、唯一键、历史数据规范化与校验）。
> 设计依据：[G1-09 §2](../../../docs/engineering/INIT-05/G1-09-缺口问题单与DB增量变更单.md)。本目录是 G2 实施产物，不修改 `database/baseline/酒店平台_DB_V1.3_全量建表DDL.sql`。

## 1. 脚本清单与执行顺序

| 顺序 | 脚本 | 作用 | 成功标志 / 退出行为 |
| --- | --- | --- | --- |
| 1 | `P0_precheck.sql` | 只读预检：MySQL 主版本、5 类枚举、默认商户引用/租户组合、owner 数量、角色重名、既有唯一键重复、V1.4 目标列/唯一键是否已存在；使用会话级临时表 `tmp_init05_v14_p0_results`，不改持久化数据 | 最后一行 `p0_result = P0_PASS` 且 `blocker_total = 0` 才能继续；`P0_BLOCKED` 必须停止 |
| 2 | `P1_schema.sql` | 7 张表 DDL：新增/修改列、生成列 `owner_guard` / `default_guard`、更新状态注释；共新增 29 列，保留既有约束 | 输出 `P1_DONE`、`expected_new_columns = 29` |
| 3 | `P2_backfill.sql` | 先执行 guard 检查默认商户既有 `request_key/request_hash`；随后单事务完成：DISABLED→SUSPENDED（version+1、刷新 update_time）、GROUP→NOT_APPLICABLE、SINGLE SUCCESS 回填 `LEGACY_INIT_<id>` 幂等键、SINGLE 历史未完成初始化→FAILED(`LEGACY_NOT_INITIALIZED`)、合规默认商户置 `is_default=1` 并回填固定 key/hash | 五步影响行数分别打印；输出 `P2_DONE`；guard 不一致抛 `ERROR 1644`（`P2 blocked: default merchant request key/hash mismatch`）且不更新数据 |
| 4 | `P3_constraints.sql` | 新增 6 个唯一键：`uk_tenant_init_request_key`、`uk_tenant_owner_guard`、`uk_tenant_role_name`、`uk_merchant_tenant_request`、`uk_merchant_tenant_default`、`uk_store_merchant_request` | 输出 `P3_DONE`、`expected_new_unique_keys = 6` |
| 5 | `P4_verify.sql` | 迁移时点校验：无 DISABLED、GROUP/SINGLE 状态与默认商户规则、每租户 is_default/owner 约束、角色重名、默认商户固定 key/hash、历史非默认商户/门店无创建幂等键、store_type 值域、29 列/6 新唯一键/7 既有唯一键齐全 | 输出 `violation_total = 0`、`p4_result = P4_PASS`；任一违规则 `P4_BLOCKED` |
| 仅回滚 | `rollback_structure.sql` | 仅结构回滚（近似 P3→P1 逆序）：删除 6 个新增索引、新增列并恢复被修改列注释 | 输出 `STRUCTURE_ROLLBACK_DONE`；**不还原 P2 改过的数据值** |

配套验证脚本、夹具与隔离 MySQL 8 运行器位于 [`database/verify/init05-db-v1.4/`](../../verify/init05-db-v1.4/README.md)；本轮证据位于 [`docs/engineering/INIT-05/evidence/G2/db-v1.4/`](../../../docs/engineering/INIT-05/evidence/G2/db-v1.4/README.md)。

## 2. 前置条件与权限

1. 基线：数据库已完整处于 DB V1.3（含既有 `database/migration/20261228_audit_log_tenant_nullable.sql`、`20261228_platform_cross_tenant_permission.sql`），MySQL 版本 >= 8.0（P0-01；本次实测 MySQL 8.0.46），字符集 `utf8mb4` / 排序规则 `utf8mb4_0900_ai_ci`。
2. 执行窗口：按 G1-09 §2.2 冻结发布顺序，在变更窗口执行迁移及发布。先完成 P0～P4，再部署新版 `hotel-platform`、`hotel-merchant` 及需要校验新字段的服务；**迁移后禁止旧版 `PlatformAuthorizationService`（仍写 `DISABLED`）和旧版创建逻辑继续写入**。不宣称零停机；若需灰度/双写，须另立变更单评审。
3. 备份：执行 P1 前完成至少 `hotel_platform`、`hotel_merchant` 的完整一致快照，记录备份文件 SHA-256，并验证可恢复性（本次验证通过隔离 `mysqldump` 快照恢复并用 `SHOW CREATE TABLE` + `CHECKSUM TABLE` 比对）。P0 为只读预检；其本身不替代备份。
4. 账号权限：P0 需 `SELECT`、`CREATE TEMPORARY TABLES`；P1/P3 需 `ALTER`；P2 需 `SELECT`、`UPDATE`、`CREATE ROUTINE`、`ALTER ROUTINE`（创建并立即删除临时存储过程 `tmp_init05_v14_p2_guard`）及 `EXECUTE`；P4 需 `SELECT` 与 `SHOW VIEW`/元数据读取。生产应由 DBA 或授权迁移账号执行并留痕。
5. 脚本均以 `hotel_platform` 为默认库、显式跨库限定 `hotel_platform.` / `hotel_merchant.` 表名。`P2_backfill.sql` 含临时存储过程创建，必须带默认库执行。

## 3. 推荐执行步骤

```bash
# 0) 变量按实际环境设置；不要将密码写入脚本或日志
MYSQL_PWD='***' mysql -uroot -h 127.0.0.1 -P 3306 --default-character-set=utf8mb4 \
  -D hotel_platform -t < P0_precheck.sql

# 1) 确认最后结果 p0_result = P0_PASS、blocker_total = 0；否则停止并人工修复/评审

# 2) 记录迁移窗口并做迁移前快照（示例）
mysqldump -uroot -h 127.0.0.1 -P 3306 --default-character-set=utf8mb4 \
  --single-transaction --routines --triggers --add-drop-database \
  --databases hotel_platform hotel_merchant > init05_before_v14.sql
sha256sum init05_before_v14.sql > init05_before_v14.sql.sha256

# 3) 依次执行，每步人工确认成功标志/退出码后再进入下一步
MYSQL_PWD='***' mysql -uroot -h 127.0.0.1 -P 3306 --default-character-set=utf8mb4 \
  -D hotel_platform -t < P1_schema.sql
MYSQL_PWD='***' mysql -uroot -h 127.0.0.1 -P 3306 --default-character-set=utf8mb4 \
  -D hotel_platform -t < P2_backfill.sql
MYSQL_PWD='***' mysql -uroot -h 127.0.0.1 -P 3306 --default-character-set=utf8mb4 \
  -D hotel_platform -t < P3_constraints.sql
MYSQL_PWD='***' mysql -uroot -h 127.0.0.1 -P 3306 --default-character-set=utf8mb4 \
  -D hotel_platform -t < P4_verify.sql
```

说明：

- `-t` 仅便于人工阅读表格；自动化脚本用 `--batch --raw` 并按成功标志/退出码判定。
- P0 脚本已设置 `SET SESSION group_concat_max_len = 65535`，避免已迁移库或大批量阻断清单的 `GROUP_CONCAT()` 截断（MyISAM/默认 1024 截断会报 `ERROR 1260`）。
- 每个脚本都是独立连接；不要将 P0～P4 合并为一个不带 `--force` 的批处理，否则无法在阻断/失败处停止。
- P0 同时面向 V1.3 未迁移库做前置判定；**已迁移库不要重跑 P0 作为幂等检查**。已迁移库会因 P0-11/P0-12（目标列/唯一键已存在）及合法的已迁移状态（P0-02C/P0-06）返回 `P0_BLOCKED`；本次夹具库重跑 P0 为 `blocker_total=38`（P0-02C=1、P0-06=2、P0-11=29、P0-12=6），属预期防重入。迁移完成后的验证使用 P4 与业务侧测试。

## 4. 结果判定与失败处置

| 脚本 | 判定 | 失败/阻断处置 |
| --- | --- | --- |
| P0 | 最后一行 `blocker_total=0, p0_result=P0_PASS` | 任一阻断项非空：立即停止，**不自动修复**、不执行 P1。按阻断编码人工处置（修正枚举、默认商户引用、owner 数量、角色重名、重复既有唯一键等）并重新做 P0；若为 P0-11/P0-12 已迁移/部分迁移，先核对迁移批次并走备份恢复或变更评审，禁止重复迁移 |
| P1 | 退出码 0，输出 `P1_DONE`；核对 `information_schema` 新增列 29 个、既有约束未变 | MySQL DDL 会隐式提交；若中途失败，立即停止，使用迁移前快照恢复后重来，或由 DBA 记录已完成对象后评审，禁止直接继续 P2/P3 |
| P2 | 先通过 guard；退出码 0，五步影响行数符合对账清单，输出 `P2_DONE` | guard 输出 `ERROR 1644`（SQLSTATE 45000）表示默认商户已有 key/hash 与固定规则不一致，更新未开始，人工处置后重新从 P0/备份开始；事务中其他错误会回滚本事务，但 P1 已提交，建议从快照恢复后重跑，禁止保留半迁移状态 |
| P3 | 退出码 0，输出 `P3_DONE` | 任一 ALTER 失败即停止；已成功的 DDL 可能已提交，直接停止并从未受影响的迁移前快照恢复，或经 DBA 评审精确清理半成品对象后再从 P0 重来；禁止半迁移状态投入运行 |
| P4 | `violation_total = 0, p4_result = P4_PASS` | `P4_BLOCKED`：不得发布新服务；保留日志/对账清单，按迁移前快照恢复并复盘；不得通过放宽校验绕过 |

P2 的确定性规则摘要（详见脚本内注释）：

- 旧 `DISABLED` → `SUSPENDED` 并 `version+1`、刷新 `update_time`；不重写历史事件。审计/Outbox 历史不删除、不重写。
- `GROUP` 的 `init_status` → `NOT_APPLICABLE`（P0 已保证无默认商户）。
- 合规 `SINGLE SUCCESS`：回填 `init_request_key = 'LEGACY_INIT_' + id`、`init_request_hash = SHA-256('LEGACY_INIT|' + id)`（仅空值补齐）。
- `SINGLE + tenant_status=PENDING + init_status IN (PENDING, PROCESSING) + default_merchant_id IS NULL`：置 `init_status=FAILED`、`init_error_code=LEGACY_NOT_INITIALIZED`、中文提示、`init_attempt_count=0`、`init_last_attempt_time=NULL`，并补 legacy key/hash；不自动创建默认商户，后续由人工重试（走 G1-06 初始化链路）。
- 通过 P0 对账的默认商户：`is_default=1`；空 key/hash 回填 `request_key = 'default:' + tenant_id`、`request_hash = SHA-256('DEFAULT_MERCHANT|' + tenant_id)`；已有非空值不一致则 guard 阻断。非默认历史商户/门店 `request_key/request_hash` 保持 NULL，不编造 `city_code/address/store_type/contact/remark`。

## 5. 迁移时点校验与限制

- **P4-08/P4-09 是迁移时点断言**：迁移时点非默认历史商户/门店必须无创建幂等 key/hash；迁移后由新接口创建的门店/商户会带 key/hash，因此 P4 不得在业务运行后当作长期不变式重复执行；持续不变量由 G1-05 对应的服务测试与运行时校验保证。
- P0-01（MySQL < 8 阻断）在本次 MySQL 8.0.46 环境只能验证通过分支，无法在当前镜像中构造低版本负向；属于已知环境限制，需在目标部署前的兼容性评审中由 MySQL 8.0 最低版本基线保障。
- P0-10A/10B 的正常生产基线中既有唯一键 `uk_tenant_user`、`uk_tenant_role_code` 存在，无法直接插入重复数据；隔离验证仅在**测试库**临时移除该既有唯一键构造重复夹具，验证 P0 能检出重复后再恢复环境重置。禁止在生产库移除既有唯一键。

## 6. 回滚与恢复

1. **完整回滚优先使用迁移前快照恢复**（恢复 `tenant_status`、`init_status`、`version`、`update_time` 等所有被 P2 规范化的数据）：
   - 先停止新服务写入，记录故障与当前状态；
   - 用迁移前快照恢复（至少 `hotel_platform`、`hotel_merchant`；本次快照使用 `mysqldump --databases` 含 `CREATE DATABASE`/`DROP TABLE IF EXISTS`，可直接在隔离验证中恢复）；若使用全实例恢复，按 DBA 变更单执行；
   - 恢复后执行本目录外的 `SHOW CREATE TABLE`、`CHECKSUM TABLE` 与关键数据核对，确认回到 V1.3 结构与迁移前数据，验证旧版 V1.3 应用可用；保留故障/恢复日志和事件、审计证据。
2. **仅结构回滚**时使用 `rollback_structure.sql`（按逆序删除新增索引/列并恢复注释）。它只适用于“只回退 schema、接受或另行处理 P2 数据已规范化影响”的受控场景；**不会**把 SUSPENDED 还原为 DISABLED、不会把 FAILED/NOT_APPLICABLE 等恢复为原值，也不能替代快照恢复。删除生成列前先删除其唯一索引（脚本已按此顺序）。
3. 本次隔离验证结果：结构回滚后的 `SHOW CREATE TABLE`（7 张目标表）与 V1.3 基线逐行一致；迁移前快照恢复后 `SHOW CREATE TABLE` 与 14 张业务/Outbox 表 `CHECKSUM TABLE` 均与迁移前夹具一致。详见证据目录 [README.md](../../../docs/engineering/INIT-05/evidence/G2/db-v1.4/README.md)。

## 7. 留痕要求

- 生产执行须记录：迁移批次、执行人、起止时间、MySQL 版本/字符集/`sql_mode`、V1.3 基线及既有迁移脚本 SHA-256、迁移前快照 SHA-256、P0/P2 对账清单、P1 列/索引核对、P4 结果、发布新版本时间与验证人；由项目负责人/授权 DBA 签核（G1-09 P4 要求）。
- 任何人工修复或阻断项处置都需单独记录原因、操作 SQL、影响行数和复核人；不得通过修改迁移脚本自动“抹平”阻断数据。
