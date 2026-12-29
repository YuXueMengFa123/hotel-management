# INIT-03 T3-03 防伪造与防绕过

- 执行日期：2026-12-29
- 依据：INIT-03 任务书 V1.2.1 §7.2、§7.4（T3-03）
- 结论：**PASS（对已落地上下文入口的伪造/直连/绕行场景验证通过；六骨架服务尚无业务端点）**

## 执行

```powershell
# 用户 Token + 伪造 X-Hotel-Context / X-Tenant-Id / X-Membership-Id / X-User-Id / X-User-Key
# 经网关访问 /hotel-platform/tenant/role/3001（本租户）和 /3002（另一租户）
# 直连 hotel-platform / hotel-merchant / hotel-ops，检查无上下文与伪造上下文
# 记录见 runtime-forged-context.txt，同一协议检查见 ../INIT-03-T3-12/runtime-protocol-check.txt
```

## 结果

- 网关清理客户端提供的上下文头；A 租户管理员伪造上下文后仍只能读取 A 租户角色 3001（业务码 200，data.tenantId=1001）。
- 读取另一租户角色 3002 返回业务码 404“角色不存在”，不返回跨租户数据。
- 无上下文直连 `hotel-platform`、`hotel-merchant` 返回 HTTP 401；直连 `hotel-ops` 返回 HTTP 200 + 业务码 403“仅允许服务身份调用”。
- 直连 `hotel-merchant` 携带伪造上下文头返回 HTTP 401（租户上下文无效）。
- 正常认证 → 平台 Feign（SERVICE 身份逐跳签名）在租户 1002 登录时返回 `scopeMerchantIds=[5003]`，来源为 `hotel-merchant`。

## 证据文件

- `runtime-forged-context.txt` — 本轮伪造头/越权角色 ID/直连请求记录。
- 自动化：`AuthFilterTest`、`HotelHeaderSanitizerTest`（见 [T3-01 unit-tests.log](../INIT-03-T3-01/unit-tests.log)）；`HotelContextFilterTest`、`TenantContextNonHttpScenariosTest`（见 [T3-04 unit-tests.log](../INIT-03-T3-04/unit-tests.log)）。
- 设计/运行细节见 [S3-03 验证记录](../../INIT-03-S3-03-上下文集建立实现与验证记录.md) 与 [S3-04/05 验证记录](../../INIT-03-S3-04-S3-05-传播与清理实现记录.md) §2.2。

## 限制

- 六个骨架服务（9303-9308）尚无业务端点/上下文过滤器；不能以“端口启动”冒充业务接口的防伪造验证。当前范围覆盖 9301、9302、9309 与网关/认证。
- 本套件不替代 T3-06 的跨租户数据隔离与 T3-12 的协议全量对照。
