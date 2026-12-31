# INIT-05 DB V1.4 隔离验证说明

> 目标：在隔离的真实 MySQL 8 容器中验证 [DB V1.4 迁移脚本](../../migration/init05-db-v1.4/README.md) 的前置检查、结构/数据迁移、唯一约束、失败保护、结构回滚与快照恢复；不连接开发共享库，不改变既有 V1.3 基线。

## 1. 一键运行

```powershell
pwsh -NoProfile -File database/verify/init05-db-v1.4/run_verification.ps1
```

- 前置：本机 Docker Desktop 可用、可拉取/已有 `mysql:8.0` 镜像（本次实际为 MySQL **8.0.46**）。脚本默认自动定位 `C:\Program Files\Docker\Docker\resources\bin\docker.exe`，也可用 `-DockerBin` 指定；可选参数：`-Image`、`-ContainerName`（默认 `init05-db-v14-verify`）、`-EvidenceDir`。
- 隔离措施：每次新建临时容器 `mysql:8.0`，**不映射任何宿主端口**；随机临时 root 密码只保存在当前进程内存中，不写入脚本/文件/日志；脚本结束时（含失败）复制容器内日志到证据目录并 `docker rm -f` 清理容器。
- 脚本会先清空证据目录下 `logs/` 与 `artifacts/` 中的旧文件，再运行全部 8 个场景；结束后写 `run-summary.txt`。控制台仅在 `ALL_PASS` 时正常结束；任何断言/命令失败会以非零退出码中止并保留已生成日志。
- 默认证据目录：[docs/engineering/INIT-05/evidence/G2/db-v1.4/](../../../docs/engineering/INIT-05/evidence/G2/db-v1.4/README.md)。

## 2. 场景与断言

| # | 场景 | 夹具/动作 | 关键断言（日志/产物） |
| --- | --- | --- | --- |
| 1 | 有效存量迁移 | `01_valid_legacy_fixture.sql`（7 类租户、9 成员、4 角色、7 商户、4 门店、平台/商户 Outbox 及配置/城市样本）→ P0 → P1 → P2 → P3 → P4 → `03_post_migration_checks.sql` | P0 `0 / P0_PASS`；P1 `P1_DONE`；P2 影响行数分别 1、1、4、2、4 并 `P2_DONE`；P3 `P3_DONE`；P4 `violation_total=0 / P4_PASS`；CHK-01～CHK-25 全部通过并 `CHECKS_PASS`（含 29 列/6 新唯一键/7 既有唯一键核对） |
| 2 | 唯一约束负向 + 正向作用域 + 残留检查 | 6 个 `constraints/neg_*.sql` 分别在事务/单语句中制造重复；`pos_01_uniqueness_scope.sql` 验证跨租户角色名/跨商户 request_key 可复用、多非 owner 可用；前后 `post_negative_residue_check.sql` | 6 个负向均 `ERROR 1062` 且命中对应索引名（`uk_tenant_owner_guard`、`uk_merchant_tenant_default`、`uk_tenant_role_name`、`uk_tenant_init_request_key`、`uk_merchant_tenant_request`、`uk_store_merchant_request`）；前后均 `RESIDUE_CHECK_PASS`；正向 `POSITIVE_UNIQUENESS_PASS 2 1 2 2` |
| 3 | 已迁移库防重入 | 对已迁移库重跑 P0 | 退出码 0（告警而非 SQL 崩溃），最终 `38 / P0_BLOCKED`（P0-02C=1、P0-06=2、P0-11=29、P0-12=6）；证明不会重复执行迁移。详见迁移 README §3 说明 |
| 4 | 仅结构回滚 | 执行 `rollback_structure.sql` | `STRUCTURE_ROLLBACK_DONE`；7 张目标表 `SHOW CREATE TABLE` 与 V1.3 迁移前基线逐行一致（`04_show_create_compare.txt` = `MATCH`） |
| 5 | 迁移前快照恢复 | 在迁移前用 `mysqldump --databases hotel_platform hotel_merchant --add-drop-database --single-transaction --routines --triggers` 生成快照并算 SHA-256；结构回滚后 DROP 两库、恢复快照 | `RESTORE_CHECK_PASS`；7 张表 `SHOW CREATE TABLE` 与 14 张业务/Outbox 表 `CHECKSUM TABLE` 均与迁移前基线 `MATCH`（`05_show_create_compare.txt`、`05_checksums_compare.txt`） |
| 6 | P2 默认商户幂等键保护 | P1 后篡改 201 的 `request_key`、205 的 `request_hash`，运行 P2 | P2 退出码 1、`ERROR 1644`、消息含 `P2 blocked: default merchant request key/hash mismatch`；`guard/p2_guard_unchanged_check.sql` 验证 `P2_GUARD_UNCHANGED_PASS`（guard 阻断前未更新任何数据：T104 仍 DISABLED/version=2、T100 仍 SUCCESS、T102/T103 未改、201/205 未被置默认） |
| 7 | P0 阻断矩阵 | `02_blocker_matrix.sql` 构造 18 个租户覆盖 P0-02A～P0-09 共 20 个阻断计数；不执行 P1/P2/P3 | P0 `20 / P0_BLOCKED`；`blocker_post_check.sql` 验证 `BLOCKER_SCHEMA_UNCHANGED_PASS`（阻断后 V1.4 目标列 0、新唯一键 0） |
| 8 | P0-10A/10B 既有唯一键重复检测 | 在隔离库临时删除既有 `uk_tenant_user`、`uk_tenant_role_code`，插入重复成员及重复角色编码夹具，再运行 P0 | P0 `2 / P0_BLOCKED`，日志含 `P0-10A` / `101:1199` 与 `P0-10B` / `101:R_TENANT_ADMIN`；证明 P0 能发现既有唯一键数据重复（生产禁止移除既有唯一键） |

## 3. 文件清单

- 夹具：`01_valid_legacy_fixture.sql`、`02_blocker_matrix.sql`、`03_existing_unique_keys_duplicates.sql`。
- 迁移后检查：`03_post_migration_checks.sql`（CHK-01～CHK-25）、`snapshot_restore_check.sql`、`blocker_post_check.sql`。
- 负向/正向/保护断言：`constraints/neg_01_dup_owner.sql`、`neg_02_dup_default_merchant.sql`、`neg_03_dup_role_name.sql`、`neg_04_dup_tenant_init_key.sql`、`neg_05_dup_merchant_request_key.sql`、`neg_06_dup_store_request_key.sql`、`pos_01_uniqueness_scope.sql`、`post_negative_residue_check.sql`、`guard/p2_guard_unchanged_check.sql`。
- 运行器：`run_verification.ps1`。
- 生成证据（默认输出）：`docs/engineering/INIT-05/evidence/G2/db-v1.4/logs/`（各步骤 SQL/断言日志）、`artifacts/`（迁移前后 `SHOW CREATE TABLE`、14 表 `CHECKSUM TABLE`、比对结果、`pre_migration_snapshot.sql` 与 SHA-256）、`run-summary.txt`。

## 4. 本次运行结果（2026-12-31，Asia/Shanghai）

- 环境：Docker Server 29.10.2；镜像 `mysql:8.0`；实际 MySQL Server `8.0.46`；代码基准 `a073a9597dc4f24959be95da1dfe1751d7cbb8d1`（`feature/init-05-platform-base`，本验证产物在后续提交加入）。
- 结果：8 个场景全部 `PASS`，`run-summary.txt` 记录 `result=ALL_PASS`。
- 关键计数：P2 影响行数 `1 / 1 / 4 / 2 / 4`；有效迁移后 `violation_total=0`、`passed_checks=25/25`；阻断矩阵 `20`；误用异常键后 P2 `ERROR 1644` 且事务前无数据变更；结构回滚 `SHOW CREATE` 7 表 `MATCH`；快照恢复 `SHOW CREATE` 7 表与 `CHECKSUM TABLE` 14 表均 `MATCH`。
- 迁移前快照 SHA-256：见 [pre_migration_snapshot.sha256.txt](../../../docs/engineering/INIT-05/evidence/G2/db-v1.4/artifacts/pre_migration_snapshot.sha256.txt)。**该快照来自合成夹具，仅用于验证恢复机制与留痕，不得当作生产备份使用。**

## 5. 发现与限制（如实记录）

1. 首轮运行暴露并修复了 3 类脚本问题：`CHK-18` 期望值写错（应为 1 条平台配置）；`P0_precheck.sql` 在已迁移库上 `GROUP_CONCAT()` 超过默认 1024 字节导致 `ERROR 1260`，已设置会话 `group_concat_max_len=65535`；`snapshot_restore_check.sql` 误查 V1.3 快照中不存在的 `init_error_code` 列，已移除该列引用。修复后全量重跑通过。
2. P0-01 仅在 MySQL 8.0.46 验证通过分支，未能在本环境构造 MySQL 5.7 负向（属环境限制；生产按 MySQL ≥ 8.0 基线执行）。
3. P0-10A/10B 仅在隔离测试库通过临时移除既有唯一键构造重复；正常基线已有唯一键，不能直接插入重复。生产迁移不得执行该测试动作。
4. P0 已迁移库重跑预期 `P0_BLOCKED`（本次 38 项），不表示迁移失败，也不可作为幂等检查；幂等防重入由 P0-11/P0-12 与迁移批次记录保证。
5. P4-08/P4-09 是迁移时点断言；业务运行后新创建的商户/门店带幂等键，不应重复运行 P4 作为长期不变式（持续不变量由 G1-05 对应的服务测试/运行时校验承担）。
6. 隔离验证使用容器内 `root` 账号；生产必须使用最小权限迁移账号并按迁移 README §2 要求授权。快照恢复验证在同一容器、同一 MySQL 版本进行，生产恢复演练仍需在目标备份/恢复方案中按 DBA 变更单实施。
