# INIT-03 T3-04 上下文清理与线程复用

- 执行日期：2026-12-29
- 依据：INIT-03 任务书 V1.2.1 §7.2、§7.3（T3-04）
- 结论：**PASS（单元/并发清理与前端切换清理证据；无新增后端生产代码）**

## 执行

```powershell
mvn -B -f backend/pom.xml -pl :ruoyi-common-core,:ruoyi-common-redis -am test `
  -Dtest="HotelContextFilterTest,TenantContextHolderTest,TenantContextNonHttpScenariosTest" `
  -Dsurefire.failIfNoSpecifiedTests=false
```

完整命令与日志：`command.txt`、`unit-tests.log`。

## 结果

- 14 个测试通过：`HotelContextFilterTest` 6、`TenantContextHolderTest` 5、`TenantContextNonHttpScenariosTest` 3。
- 覆盖同线程连续 A/B 请求、异常路径清理、线程池复用、非 HTTP 场景（定时/导出/回调/重试机制）；测试断言 ThreadLocal/MDC 清理与无租户串号。
- 前端切换清理：租户切换成功后清理动态路由、KeepAlive、权限状态并整页 reload；相关运行证据见 [S3-06 实现记录](../../INIT-03-S3-06-认证集成与前端租户切换实现记录.md) §1.2、§2.3（含 Playwright 交互）。

## 证据文件

- `command.txt`、`unit-tests.log`
- 前端/运行参考：[S3-06 实现记录](../../INIT-03-S3-06-认证集成与前端租户切换实现记录.md) §2.3。
- 上下文协议/异常清理日志见 [T3-03 runtime](../INIT-03-T3-03/runtime-forged-context.txt) 与 [T3-12 runtime](../INIT-03-T3-12/runtime-protocol-check.txt)。

## 限制

- S3-08 本轮未重新运行 Playwright 浏览器交互；前端证据引用 S3-06 已验证版本，前端无新增租户切换改动。
- 非 HTTP 用例是机制级验证；当前无真实导出/回调业务入口。
