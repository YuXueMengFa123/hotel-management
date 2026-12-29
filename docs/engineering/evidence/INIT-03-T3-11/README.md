# INIT-03 T3-11 租户操作审计

- 执行日期：2026-12-29（S3-08 复跑后重新生成字段校验）
- 依据：INIT-03 任务书 V1.2.1 §7.7、T3-11；用户 m05349 批准审计方案
- 结论：**PASS（六类业务审计均有样例；必填字段缺失 0；空租户/操作者未写原因 0；敏感模式命中 0）**

## 执行

```powershell
# 查询 hotel_ops.ht_business_audit_log：
# 1) business_type/action/result_status 组合覆盖与总行数
# 2) 必填字段缺失
# 3) tenant_id/operator_id 为空时 detail_json 必须带 tenantIdReason/operatorIdReason
# 4) 敏感模式与伪造身份检查
# SQL 与输出见 audit-field-check.txt / audit-samples.txt
```

## 结果（截至 2026-12-29 10:11 的本地合成数据）

- 总记录数：**107** 行，10 种 `business_type/action/result_status` 组合。
- 必填字段（`operator_type`、`business_type`、`action`、`request_id`、`result_status`）缺失：**0**。
- 空 `tenant_id` 30 行，均携带 `tenantIdReason`；空 `operator_id` 20 行，均携带 `operatorIdReason`。
- 敏感模式（password / access_token / refresh_token / idcard / creditcard / cvv）命中：**0**。
- 伪造身份值（9999/-1）命中：**0**。
- 六类事件覆盖：`AUTH_LOGIN`（成功 65/失败 20）、`AUTH_TENANT_SWITCH`（成功 6/拒绝 9）、`MEMBERSHIP_ROLE_GRANTED`（成功 1/失败 1）、`MEMBERSHIP_ROLE_REVOKED`（成功 1）、`MEMBERSHIP_STATUS_CHANGED`（2）、`PLATFORM_CROSS_TENANT`（1）；另有 `ACCESS_DENIED`（1）。
- 记录失败原因/拒绝事件详情、请求追踪标识与操作所使用/目标的租户/成员信息（详见样例）；`request_id` 为网关请求 ID、业务 traceId 或服务端生成 UUID。
- 审计写入失败即拒绝（503）与 DB/Outbox 回滚已由 S3-07 本地验证与 `PlatformAuthorizationServiceTest` 覆盖。

## 证据文件

- `audit-field-check.txt` — 最新字段与覆盖统计（107 行）。
- `audit-samples.txt` — 每类组合最新样例（包含登录/切换/授权/审计样例）。
- S3-07 审计实现/失败即拒绝运行证据：[S3-07 实现与验证记录](../../INIT-03-S3-07-实现与验证记录.md) §4、§6。
- 自动化：`AuditServiceTest`、`HotelAuditClientTest`、`PlatformAuditServiceTest`、`PlatformAuthorizationServiceTest`、`TokenControllerTest`、`AuthAuditServiceTest`（见 T3-01/T3-08 日志）。

## 限制

- 审计行来自本地合成运行时测试，不代表生产审计留存周期/归档策略。
- T3-11 要求 6 类业务事件，不包含纯只读查询审计；`PLATFORM_CROSS_TENANT` 是平台跨租户只读授权审计（业务事件 6 类中的平台事件）。
- 登录失败的 `tenant_id` 不采用客户端请求值（避免伪造），该口径由 S3-07 设计与运行时用例确认。
