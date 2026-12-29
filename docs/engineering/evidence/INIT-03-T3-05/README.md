# INIT-03 T3-05 异步事件、Outbox 与上下文传播

- 执行日期：2026-12-29（本轮补测上下文/事件单测；运行样例为 2026-12-28）
- 依据：INIT-03 任务书 V1.2.1 §7.2、§7.4（T3-05）；用户批准采用 RocketMQ
- 结论：**PASS（事件签名/来源校验/Outbox 机制与运行样例；真实业务导出/回调入口尚不存在，按“未具备业务入口”记录）**

## 执行

```powershell
mvn -B -f backend/pom.xml -pl :ruoyi-common-core,:hotel-platform -am test `
  -Dtest="HotelEventTokenTest,TenantContextNonHttpScenariosTest,PlatformAuthorizationEventHandlerTest" `
  -Dsurefire.failIfNoSpecifiedTests=false
```

命令与日志：`command.txt`、`unit-tests.log`。

## 结果

- 10 个测试通过：`HotelEventTokenTest` 5、`TenantContextNonHttpScenariosTest` 3、`PlatformAuthorizationEventHandlerTest` 2。
- 事件信封包含 `eventId`、`eventType`、`eventVersion`、`occurredAt`、`traceId`、`tenantId`、业务主键、`sourceService`，按 EdDSA JWS 签名；验签后校验签发者、来源服务、事件类型白名单和载荷租户一致性，再恢复 SERVICE 上下文。
- 运行样例：最新 Outbox 行 `5220680147800834186`（租户 1002、`MEMBERSHIP_STATUS_CHANGED`、`publish_status=SUCCESS`、`retry_count=0`）；消费者日志记录 `Verified platform event type=... eventId=... tenantId=... traceId=...`（GRANTED/REVOKED/STATUS_CHANGED 四条）。
- S3-09 依赖治理回归（2026-12-29）：重建并重启 `hotel-platform` 后，RocketMQ 消费者正常启动；通过 SERVICE 上下文执行角色撤销/授予（租户 1002、成员 2002、角色 3002）均返回 200，Outbox 行 `676266344775044568`（REVOKED）与 `1577737113886147984`（GRANTED）为 `SUCCESS`、`retry_count=0`，消费者日志验签并处理两条事件（traceId `t3-08-service-verify`），审计表同步记录 GRANTED/REVOKED SUCCESS。详见 `dependency-remediation-regression.txt`。
- 平台写业务表与写 Outbox 同库事务；发布由 `PlatformOutboxPublisher` 按间隔扫描并签名发送。

## 证据文件

- `command.txt`、`unit-tests.log`
- `outbox-sample.txt` — Outbox 样例（字段截取/可读化）。
- `consumer-log.txt` — 平台消费者验签日志摘录（2026-12-28 18:26）。
- `dependency-remediation-regression.txt` — S3-09 依赖治理后的平台重启与 T3-05 回归证据。
- 运行与 Outbox 机制详情：[S3-04/S3-05 实现记录](../../INIT-03-S3-04-S3-05-传播与清理实现记录.md) §1.1、§2.2。

## 限制

- 仓库当前没有真实导出/回调/重试业务入口；`TenantContextNonHttpScenariosTest` 是显式 `runWith`/`callWith` 的机制级用例，不等于业务端到端验证。
- Outbox 样例中的 payload 是业务数据内层；完整 JWS 事件字段由 publisher/signer 生成，单元测试覆盖签名与必填字段。
- 消息中间件为本地 Docker RocketMQ 5.3.1；生产权限/卷配置需单独设计。
