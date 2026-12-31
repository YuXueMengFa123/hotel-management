# INIT-05 DB V1.4 隔离验证证据（2026-12-31）

## 1. 范围与结论

- 本目录归档 G2 的 **DB V1.4**（G1-09 §2）迁移脚本在隔离真实 MySQL 8 环境中的执行日志、断言与回滚/快照恢复证据；不代表 G2 阶段整体通过或 G3 验收通过。
- 脚本位置：[database/migration/init05-db-v1.4/](../../../../../../database/migration/init05-db-v1.4/README.md)、[database/verify/init05-db-v1.4/](../../../../../../database/verify/init05-db-v1.4/README.md)。
- 结论：**8 个验证场景全部 PASS**（`run-summary.txt`: `result=ALL_PASS`）；执行器各断言全部通过，详见 [run-console.log](run-console.log)。

## 2. 执行环境与可复现性

- 时间：2026-12-31 15:12–15:15（Asia/Shanghai；以 `run-summary.txt` 的 `run_at_local` 为准）。
- 宿主：Windows；Docker Server 29.10.2；镜像 `mysql:8.0`；容器内实际 MySQL Server **8.0.46**。
- 隔离方式：临时容器 `init05-db-v14-verify`，不映射宿主端口；每次运行创建随机临时 root 密码（仅进程内存，不落盘/不写入日志）；结束后 `docker rm -f` 清理容器；未连接本地开发共享 MySQL 服务。
- 执行命令：`pwsh -NoProfile -File database/verify/init05-db-v1.4/run_verification.ps1`；控制台输出归档为 `run-console.log`，环境/结果摘要归档为 [run-summary.txt](run-summary.txt)。
- 代码基准：`a073a9597dc4f24959be95da1dfe1751d7cbb8d1`（`feature/init-05-platform-base`）；本轮 DB V1.4 迁移脚本/验证产物随后续提交加入。

## 3. 场景结果与证据索引

| # | 场景 | 结果与关键证据 |
| --- | --- | --- |
| 1 | 有效存量 P0→P1→P2→P3→P4 + 迁移后数据断言 | P0 `0 / P0_PASS`（[01_03_P0_precheck.log](logs/01_03_P0_precheck.log)）；P2 影响行数依次 `1 / 1 / 4 / 2 / 4`（[01_05_P2_backfill.log](logs/01_05_P2_backfill.log)）；P4 `violation_total=0 / P4_PASS`（[01_07_P4_verify.log](logs/01_07_P4_verify.log)）；CHK-01～CHK-25 通过、`CHECKS_PASS`（[01_08_post_migration_checks.log](logs/01_08_post_migration_checks.log)） |
| 2 | 唯一约束负向 + 正向作用域 + 残留检查 | 6 个负向脚本均 `ERROR 1062` 且命中对应新唯一键：[neg_01](logs/02_01_neg_01_dup_owner.log)、[neg_02](logs/02_02_neg_02_dup_default_merchant.log)、[neg_03](logs/02_03_neg_03_dup_role_name.log)、[neg_04](logs/02_04_neg_04_dup_tenant_init_key.log)、[neg_05](logs/02_05_neg_05_dup_merchant_request_key.log)、[neg_06](logs/02_06_neg_06_dup_store_request_key.log)；前后残留检查 `RESIDUE_CHECK_PASS`（[02_07](logs/02_07_post_negative_residue_check.log)、[02_09](logs/02_09_post_positive_residue_check.log)）；跨租户/跨商户合法复用与多非 owner `POSITIVE_UNIQUENESS_PASS 2 1 2 2`（[02_08](logs/02_08_positive_uniqueness_scope.log)） |
| 3 | 已迁移库重跑 P0 防重入 | 退出码 0，输出 `38 / P0_BLOCKED`（P0-02C=1、P0-06=2、P0-11=29、P0-12=6；[03_01_p0_reentry_after_migration.log](logs/03_01_p0_reentry_after_migration.log)）。这是预期的防重入阻断，不是 SQL 崩溃；已迁移库不得把 P0 当作幂等检查 |
| 4 | 仅结构回滚 | `STRUCTURE_ROLLBACK_DONE`（[04_01_rollback_structure.log](logs/04_01_rollback_structure.log)）；7 张目标表 `SHOW CREATE TABLE`（112 行）与 V1.3 基线逐行 `MATCH`（[04_show_create_compare.txt](artifacts/04_show_create_compare.txt)、[回滚后 DDL](artifacts/04_after_structure_rollback_show_create.txt)） |
| 5 | 迁移前快照恢复 | `RESTORE_CHECK_PASS`（[05_03_snapshot_restore_check.log](logs/05_03_snapshot_restore_check.log)）；恢复后 7 表 `SHOW CREATE TABLE`（112 行）与 14 表 `CHECKSUM TABLE`（14 行）均与迁移前基线 `MATCH`（[05_show_create_compare.txt](artifacts/05_show_create_compare.txt)、[05_checksums_compare.txt](artifacts/05_checksums_compare.txt)）；快照文件 [pre_migration_snapshot.sql](artifacts/pre_migration_snapshot.sql)、SHA-256 见 [pre_migration_snapshot.sha256.txt](artifacts/pre_migration_snapshot.sha256.txt)（`41bd33b7af46da8b4d07c781bbabd4d1b69f50c2ea70336bef401077d27d336e`，以归档文件为准） |
| 6 | P2 默认商户幂等键不一致保护 | P2 退出码 1、`ERROR 1644` 且消息为 `P2 blocked: default merchant request key/hash mismatch`（[06_06_P2_guard_blocked.log](logs/06_06_P2_guard_blocked.log)）；`P2_GUARD_UNCHANGED_PASS`（[06_07_p2_guard_unchanged_check.log](logs/06_07_p2_guard_unchanged_check.log)）证明 guard 在任何 UPDATE 前阻断，T104 仍 `DISABLED/version=2`、T100 仍 `SUCCESS`、T102 `PENDING`、201/205 未被置默认 |
| 7 | P0 阻断矩阵 | P0 `20 / P0_BLOCKED`（[07_03_P0_blocker.log](logs/07_03_P0_blocker.log)）；阻断后目标 V1.4 列=0、新唯一键=0、租户行数 18，`BLOCKER_SCHEMA_UNCHANGED_PASS`（[07_04_blocker_schema_unchanged.log](logs/07_04_blocker_schema_unchanged.log)） |
| 8 | P0-10A/10B 既有唯一键重复检测 | 隔离库临时移除 `uk_tenant_user`/`uk_tenant_role_code` 构造重复后，P0 `2 / P0_BLOCKED`，日志含 `P0-10A`/`101:1199` 与 `P0-10B`/`101:R_TENANT_ADMIN`（[08_05_P0_detects_existing_duplicates.log](logs/08_05_P0_detects_existing_duplicates.log)） |

补充：正向/负向用例的残留检查均确认 `tenant_rows=7`、V1.4 列/索引保留、测试数据未残留；阻断矩阵的 `BLOCKER_SCHEMA_UNCHANGED_PASS` 确认未执行任何 DDL；P2 guard 失败时五步更新均未发生（由 [06_07 日志](logs/06_07_p2_guard_unchanged_check.log) 的原始值核对）。`01_04_P1_schema.log` / `01_06_P3_constraints.log` 分别记录 `P1_DONE` 与 `P3_DONE`。

## 4. 产物索引

- [run-console.log](run-console.log)：完整执行器控制台输出（所有 ASSERT OK、场景标记、最终 `=== ALL_PASS ===`；`exit=0`）。
- [run-summary.txt](run-summary.txt)：运行时间、Docker/MySQL 版本、代码基准、场景列表与 `result=ALL_PASS`。
- `logs/`：各场景 SQL 与断言输出（含夹具加载、负向错误、P0 阻断矩阵、P2 guard 断言、结构回滚、快照恢复检查）。
- `artifacts/`：迁移前/回滚后/恢复后 `SHOW CREATE TABLE`、14 表 `CHECKSUM TABLE`、比对结果、快照及 SHA-256。

## 5. 本轮发现并修复的问题（实现留痕）

1. 构建测试夹具时修正：`ht_tenant` 主键是 `id` 而非 `tenant_id`（P0/P2/P4 关联条件统一为 `t.id = m.tenant_id`）；有效夹具不再向 V1.3 `ht_platform_config` 写入尚不存在的 `version`；加载 V1.3 基线时不能指定尚不存在的 `-D hotel_platform`。
2. 首轮运行 `CHK-18` 期望 2 条平台配置，实际夹具仅 1 条，契约期望值改为 1。
3. `P0_precheck.sql` 重跑已迁移库时，`P0-11` 的 `GROUP_CONCAT()` 超过默认 1024 字节报 `ERROR 1260: Row 26 was cut by GROUP_CONCAT()`；已在 P0 开头加 `SET SESSION group_concat_max_len = 65535;`，修复后重跑通过。
4. `snapshot_restore_check.sql` 误引用 V1.3 快照中不存在的 V1.4 列 `init_error_code`（`Unknown column ... in 'where clause'`）；已移除该列条件，仅验证 V1.3 恢复态字段。
5. 上述修复后重新执行完整脚本（最终 `run-console.log` / 快照哈希即来自最终一次全量运行）。

## 6. 限制与注意事项

- **P0-01**：仅在 MySQL 8.0.46 验证通过分支，未能在本环境构造 MySQL 5.7 负向；生产按 MySQL ≥ 8.0 基线执行。
- **P0-10A/10B**：正常 V1.3 基线已有 `uk_tenant_user`、`uk_tenant_role_code`，不能直接插入重复数据；仅在隔离测试库临时移除既有唯一键构造重复并验证 P0 检出，随后场景重置。生产禁止执行该动作。
- **P0 重入**：已迁移库预期 `P0_BLOCKED`（本次 38 项，含 P0-02C/P0-06 对已规范化状态的识别及 P0-11/P0-12 对目标列/索引的识别），不是幂等检查；防重复迁移由 P0-11/P0-12 与迁移批次记录保证。
- **P4-08/P4-09 时点性**：迁移时点非默认历史商户/门店不得有创建幂等 key/hash；迁移后新业务写入 key/hash 属正常，不应在运行期重复执行 P4 作为长期不变式。
- **快照**：`artifacts/pre_migration_snapshot.sql` 来自合成夹具，仅用于证明恢复机制与留痕，**不是生产备份**；生产备份/恢复演练须按 DBA 变更单在目标环境实施。
- **权限**：隔离验证使用容器内 `root`；生产需按迁移 README §2 使用最小权限迁移账号（含 P2 临时存储过程所需 routine 权限）。
- 快照/恢复在同一容器同一 MySQL 版本内完成；本次未在目标生产/真实备份系统上执行恢复演练，G2 本项不替代 G3 运行态验收。
