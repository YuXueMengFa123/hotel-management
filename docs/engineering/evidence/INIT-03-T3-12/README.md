# INIT-03 T3-12 内部信任协议符合性

- 执行日期：2026-12-29
- 依据：INIT-03 任务书 V1.2.1 §6/§7；S3-03A 内部上下文信任协议设计
- 结论：**已落地服务符合（网关、认证、平台、商户、Ops）；6 个骨架服务尚无业务入口，协议接入待业务实现时验证。**

## 六项设计对照

| 设计要点 | 实现/证据 | 结果 |
|---|---|---|
| 1. 网关确认用户身份与当前 Membership | `AuthFilter`：用户 JWT -> Redis 会话 -> 租户/成员版本校验 -> 签发上下文；`AuthFilterTest`、T3-02 runtime | PASS（已验证范围） |
| 2. 可信上下文载体 | `X-Hotel-Context` JWS compact；EdDSA(Ed25519)；claims ver/iss/aud/origin/principalType/tenantId/membershipId/userId/traceId/scope/clientSource/iat/exp；`HotelContextTokenTest`、T3-02 | PASS |
| 3. 下游必须验签并核对来源/受众/主体 | `HotelContextVerifier` + `HotelContextFilter`；平台/商户/Ops 接入；无上下文/伪造上下文 401 / SERVICE-only 403；`runtime-protocol-check.txt`、`AuthFilterTest` | PASS（已验证范围） |
| 4. 防绕过（客户端不能提供/覆盖上下文） | 网关先移除客户端 `X-Hotel-Context`/`X-Tenant-Id` 等头再签发；`HotelHeaderSanitizerTest`、`HotelHeaderCleanupFilter`、T3-03 | PASS |
| 5. 内部调用 Feign 重新签发，不直接复用原 Token | `HotelContextFeignInterceptor` 保留 origin/exp，按目标 `aud` 重签，`principalType=SERVICE`（内部）或保留 USER/PLATFORM；`TenantMembershipClient`/`TenantMerchantScopeClient`；auth 经 Feign 到 merchant 返回 5003 | PASS |
| 6. 异步事件使用 JWS 事件信封，消费端验签 | `HotelEventSigner/Verifier`；`PlatformOutboxPublisher` + `PlatformAuthorizationEventHandler`；`HotelEventTokenTest`/`PlatformAuthorizationEventHandlerTest`、T3-05 outbox/consumer 日志 | PASS |

## 关键协议不变量

- 用户入站只能带用户 JWT；网关忽略客户端提供的上下文头。
- 内部调用上下文必须逐跳重签，`aud` 必须等于目标服务名，`typ` 与 `alg` 固定，`exp` 短时；签名由环境密钥对保证，密钥不写入代码/仓库。
- SERVICE 身份只允许内部端点；用户上下文不能调用 SERVICE-only 接口（T3-03/T3-07 已测）。
- 事件消费者不信任外部消息头中的来源；从已验签信封读取 `sourceService/tenantId/eventType` 并校验白名单。

## 证据文件

- `runtime-protocol-check.txt` — 伪造头、直连、Feign 范围解析、SERVICE-only 等 2026-12-29 运行记录（同 T3-03 文件）。
- 代码/自动测试：`HotelContextTokenTest`、`AuthFilterTest`、`HotelHeaderSanitizerTest`、`TenantMembershipClientTest`、`TenantMerchantScopeClientTest`、`HotelEventTokenTest`、`PlatformAuthorizationEventHandlerTest`（见 T3-01/T3-04/T3-05/T3-08 日志）。
- 设计与历史运行：[S3-03A 设计](../../INIT-03-S3-03A-内部上下文信任协议设计说明_V0.1.md)、[S3-03 验证记录](../../INIT-03-S3-03-上下文集建立实现与验证记录.md)、[S3-04/05 验证记录](../../INIT-03-S3-04-S3-05-传播与清理实现记录.md)。

## 限制

- 6 个骨架服务（product/inventory/order/trade/member/message）没有业务接口或过滤器，不能做本轮协议运行验证；仅确认端口启动。其未来业务接口必须复用统一组件并补验。
- 网关/认证/平台/商户/Ops 的协议代码已通过自动测试与本轮运行；完整独立评审仍按 S3-10 进行。
- 未对生产环境密钥轮换/外部 IdP 集成进行验证（不在本阶段范围）。
