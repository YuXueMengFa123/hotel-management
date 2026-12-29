# INIT-03 T3-06 数据隔离三层检查

- 执行日期：2026-12-29（S3-10 独立评审修复后重跑自动化与静态扫描）
- 依据：INIT-03 任务书 V1.2.1 §7.5、T3-06；[S3-07 已批准设计](../../INIT-03-S3-07-数据隔离与平台审计补充设计_V0.1.md)
- 结论：**已执行静态扫描、Guard/JDBC/MyBatis 自动化与最小运行时对抗；批量/真实缓存/导出/回调业务入口未具备，相关项按未执行记录，不标为全量 PASS。项目负责人已接受“当前无业务入口、后续补验”的当前缺口（m09147）。**

## 执行

```powershell
mvn.cmd -B -f backend/pom.xml -pl :ruoyi-common-core,:ruoyi-common-redis -am test `
  '-Dtest=TenantSqlGuardTest,TenantSqlInterceptorTest,TenantJdbcTemplateTest,TenantTableCatalogTest' `
  '-Dsurefire.failIfNoSpecifiedTests=false'
pwsh -NoProfile -File scripts/tenant-sql-scan.ps1 `
  -OutputPath docs/engineering/INIT-03-S3-07-租户SQL静态扫描报告.md
```

命令/日志：`command.txt`、`unit-tests.log`（注意：脚本要求 PowerShell 7，使用 `pwsh` 而非 Windows PowerShell 5.1）；静态扫描报告：[INIT-03-S3-07-租户SQL静态扫描报告](../../INIT-03-S3-07-租户SQL静态扫描报告.md)。

## 结果

- 自动化 **45 个测试通过**：`TenantSqlGuardTest` 30、`TenantSqlInterceptorTest` 8、`TenantJdbcTemplateTest` 6、`TenantTableCatalogTest` 1；`BUILD SUCCESS`、0 failures/errors/skipped。
- 目录：65 张租户业务表 + 5 张模型表（3 张全局表、9 张 Outbox）；`ht_message_template` 支持 `tenant_id = ? OR tenant_id = 0`。
- Guard 校验参数化 `tenant_id = ?`（或共享模板 OR 0），INSERT 必须显式参数化写 `tenant_id`；拒绝未知表、无上下文、写全局表、嵌套/无法静态判定的 SQL；拒绝全部注释标记（`/*`、`*/`、`--`、`#`）避免 MySQL 可执行注释绕过；拒绝 INSERT ON DUPLICATE KEY UPDATE；拒绝 schema/database 限定表；日志只记表名/参数索引，不记参数值。
- MyBatis 拦截器覆盖 `query(6 args)`、`queryCursor(3 args)` 等签名，并由 `TenantSqlInterceptorTest` 覆盖。
- 静态扫描报告记录 65/65 张业务表覆盖、未受控 SQL 文件 0；特殊 SQL/例外清单与结论见该报告。
- 最小运行时对抗：A 租户用户通过 `/hotel-platform/tenant/role/{roleId}` 读取 B 租户角色返回 404，无数据泄露（[T3-03 runtime](../INIT-03-T3-03/runtime-forged-context.txt)）。
- 上下文传播/防伪造与版本失效见 T3-03、T3-08；线程与异常路径清理见 T3-04。

## 未执行/限制

- **批量**：当前业务代码没有真实批量写入入口；Guard 明确拒绝多行 INSERT，MyBatis/JDBC 入口按单条 SQL 校验；没有可执行批量业务路径证据。
- **缓存**：没有业务结果缓存；失效通过授权版本键（Redis）拒绝旧会话验证（T3-08）。
- **导出/回调**：当前无真实业务入口，仅机制级用例（T3-05/T3-04）。
- **真实酒店业务 Mapper/SQL**：当前尚未实现；S3-07 记录 §7 已列出，未来接入时须按同一 Guard 规则补动态 SQL 静态与运行时证据。
- 因此 B3-006 的“批量/缓存/导出/真实业务 SQL”部分不能宣称已经全量通过；待对应业务实现与验收补充。负责人已确认当前按该口径验收并后续补验。
