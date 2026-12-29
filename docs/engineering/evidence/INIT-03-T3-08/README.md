# INIT-03 T3-08 状态变更与失效

- 执行日期：2026-12-29（自动化补测；运行样例引用 2026-12-28）
- 依据：INIT-03 任务书 V1.2.1 §7.2、§7.4（T3-08）；用户批准的平台状态变更接口
- 结论：**PASS（自动化；失效最长延迟 5 秒；本轮未改生产代码）**

## 执行

```powershell
mvn -B -f backend/pom.xml -pl :ruoyi-common-redis,:ruoyi-auth,:hotel-platform -am test `
  -Dtest="TenantAuthzVersionServiceTest,TokenControllerTest,TenantSessionServiceTest,PlatformAuthorizationServiceTest" `
  -Dsurefire.failIfNoSpecifiedTests=false
```

命令/日志：`command.txt`、`unit-tests.log`。用例分布：redis 3、auth 19（TokenController 6 + TenantSessionService 13）、platform 8，合计 30。

## 结果

- 版本键 `tenant:authz:tenant:{id}:version`、`tenant:authz:membership:{id}:version` 经 Redis Lua 原子递增；版本键缺失/递增失败 fail-closed（`TenantAuthzVersionServiceTest`）。
- 平台三个 SERVICE-only 状态接口：租户停用/启用、Membership 停用/启用、撤销角色；每次变更写 Outbox、递增版本并写审计。审计写入失败会回滚状态/授权变更（`PlatformAuthorizationServiceTest`）。
- 旧 Token 失效：本地运行将 1002 租户/成员版本键改变后，旧 Token 经网关返回业务码 401 `租户授权状态已变化，请重新登录或切换租户`；停用后约 1.019 秒请求被拒（阈值 5 秒）。
- 运行变更（2026-12-28）：分别停用租户、停用 Membership、撤销角色后旧用户 Token 均被拒；数据已恢复 ACTIVE 和原角色绑定，见 [S3-04/S3-05 记录](../../INIT-03-S3-04-S3-05-传播与清理实现记录.md) §2.2。

## 证据文件

- `command.txt`、`unit-tests.log`
- 运行时记录：[S3-04/S3-05 实现记录](../../INIT-03-S3-04-S3-05-传播与清理实现记录.md) §2.2（T3-08 条目）
- 审计失败回滚/失败即拒绝运行记录：[S3-07 实现与验证记录](../../INIT-03-S3-07-实现与验证记录.md) §6

## 限制

- 本轮没有重新执行本地状态停用脚本；运行结论来自已留档的 S3-04/05 本地验证与 S3-08 自动化。
- 审计失败时 Redis 版本递增不在 MySQL 事务内（安全方向是拒绝旧会话）；该口径需在验收阶段确认（S3-07 记录 §7 已标明）。
