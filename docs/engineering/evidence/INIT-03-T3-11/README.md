# INIT-03 T3-11 租户操作审计

- 执行日期：2026-12-29（S3-08 复跑后重新生成字段校验；S3-10 独立评审后补充自动化测试）
- 依据：INIT-03 任务书 V1.2.1 §7.7、T3-11；用户 m05349 批准审计方案
- 结论：**PASS（六类业务审计均有样例；必填字段缺失 0；空租户/操作者未写原因 0；敏感模式命中 0；审计自动化测试已补齐并通过）**

## 执行

```powershell
# 查询 hotel_ops.ht_business_audit_log：
# 1) business_type/action/result_status 组合覆盖与总行数
# 2) 必填字段缺失
# 3) tenant_id/operator_id 为空时 detail_json 必须带 tenantIdReason/operatorIdReason
# 4) 敏感模式与伪造身份检查
# SQL 与输出见 audit-field-check.txt / audit-samples.txt
# 自动化：由 S3-09/T3-01 的完整 test 日志覆盖（185 tests 口径）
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

## 自动化测试（S3-10 独立评审后补齐）

完整 `mvn test` 当前为 **185 tests / 0 failures / 0 errors**，以下审计相关测试类均存在并通过：

| 测试类 | 数量 | 覆盖要点 |
|---|---:|---|
| `AuditServiceTest` | 6 | 正常落库列映射；空租户/操作人仅在带原因时可接受；必填原因缺失拒绝；枚举/超长字段拒绝；敏感键与嵌套字符串值拒绝；非法事件不触达 JDBC |
| `InternalAuditControllerTest` | 4 | 仅接受 `SERVICE` 已验签上下文；拒绝 USER/非法上下文且不写审计；落库失败返回 503 |
| `HotelAuditClientTest` | 6 | SERVICE JWS、trace/requestId 传递、成功解析审计 ID；缺 requestId 不发请求；HTTP/业务/配置失败均 503；非数字返回不收窄 |
| `PlatformAuditServiceTest` | 6 | 必填列映射；空租户/操作者自动补原因；拒绝事件带已验签操作者和 trace；审计客户端异常不吞 |
| `AuthAuditServiceTest` | 7 | 登录成功且空租户时说明原因；登录失败不信任请求 tenant/membership；切换成功记录前后租户；切换失败保留可信当前租户；无当前用户时说明空租户和空操作者；审计异常向调用方传播 |

另有 `PlatformAuthorizationServiceTest`（8）覆盖审计失败使状态/授权变更整体失败（503 或异常），`TokenControllerTest`（6）覆盖登录成功/切换审计失败时新 token 清理与旧 token 保留。完整测试日志见 [T3-01 证据](../INIT-03-T3-01/README.md) 与 [T3-09 证据](../INIT-03-T3-09/README.md)。

## 证据文件

- `audit-field-check.txt` — 最新字段与覆盖统计（107 行）。
- `audit-samples.txt` — 每类组合最新样例（包含登录/切换/授权/审计样例）。
- S3-07 审计实现/失败即拒绝运行证据：[S3-07 实现与验证记录](../../INIT-03-S3-07-实现与验证记录.md) §4、§6。
- 自动化：见上表和 S3-09/T3-01 完整测试日志（不得再引用不存在的测试类）。

## 限制

- 审计行来自本地合成运行时测试，不代表生产审计留存周期/归档策略。
- T3-11 要求 6 类业务事件，不包含纯只读查询审计；`PLATFORM_CROSS_TENANT` 是平台跨租户只读授权审计（业务事件 6 类中的平台事件）。
- 登录失败的 `tenant_id` 不采用客户端请求值（避免伪造），该口径由 S3-07 设计与运行时用例确认。
