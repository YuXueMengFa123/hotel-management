# INIT-03 S3-07 租户 SQL 静态扫描报告

- 生成命令：`pwsh -NoProfile -File scripts/tenant-sql-scan.ps1 -OutputPath docs/engineering/INIT-03-S3-07-租户SQL静态扫描报告.md`
- 扫描范围：`backend/hotel-services`、`backend/ruoyi-auth`、`backend/ruoyi-modules`、`backend/ruoyi-common`、`backend/ruoyi-gateway` 的 `src/main` Java/XML；排除 `target`、`src/test`、表目录定义和审计事件 DTO。
- 表目录：租户业务表 65、模型表 5（`ht_tenant` 不入通用守卫，通用守卫租户表 69）、全局表 3；`ht_message_template.tenant_id=0` 共享模板规则见 `TenantSqlGuard`。
- 未受控 SQL 文件：**0**（T3-06 要求 0）。

## 1. 运行时 SQL 引用清单

| 文件 | 表 | 目录外表 | 归类 | 依据 |
|---|---|---|---|---|
| `backend/hotel-services/hotel-ops/src/main/java/com/ruoyi/hotel/ops/service/AuditService.java` | ht_business_audit_log |  | EXCEPTION | hotel-ops 受信审计写入（m05349 批准的受控例外） |
| `backend/hotel-services/hotel-platform/src/main/java/com/ruoyi/hotel/platform/repository/PlatformMembershipRepository.java` | ht_tenant, ht_tenant_membership, ht_tenant_membership_role, ht_tenant_role, ht_tenant_role_permission |  | EXCEPTION | 平台内部 Membership/租户状态/角色查询（m05349 批准的受控例外） |
| `backend/hotel-services/hotel-platform/src/main/java/com/ruoyi/hotel/platform/repository/PlatformOutboxRepository.java` |  | ht_event_outbox | EXCEPTION | 平台 Outbox 内部访问（受控例外） |
| `backend/hotel-services/hotel-platform/src/main/java/com/ruoyi/hotel/platform/repository/TenantRoleRepository.java` | ht_tenant_role, ht_tenant_role_permission |  | GUARDED | TenantJdbcTemplate/TenantSqlGuard 或 MyBatis TenantSqlInterceptor |

## 2. 65 张租户业务表覆盖清单

| # | 表 | 运行时 SQL 引用 |
|---|---|---|
| 1 | `ht_account_ledger` | 无运行时 SQL 直接引用 |
| 2 | `ht_business_audit_log` | backend/hotel-services/hotel-ops/src/main/java/com/ruoyi/hotel/ops/service/AuditService.java [EXCEPTION] |
| 3 | `ht_business_task` | 无运行时 SQL 直接引用 |
| 4 | `ht_callback_record` | 无运行时 SQL 直接引用 |
| 5 | `ht_commission_detail` | 无运行时 SQL 直接引用 |
| 6 | `ht_commission_rule` | 无运行时 SQL 直接引用 |
| 7 | `ht_coupon_receive_record` | 无运行时 SQL 直接引用 |
| 8 | `ht_coupon_template` | 无运行时 SQL 直接引用 |
| 9 | `ht_coupon_use_record` | 无运行时 SQL 直接引用 |
| 10 | `ht_data_export_record` | 无运行时 SQL 直接引用 |
| 11 | `ht_guest` | 无运行时 SQL 直接引用 |
| 12 | `ht_hourly_package` | 无运行时 SQL 直接引用 |
| 13 | `ht_hourly_price_rule` | 无运行时 SQL 直接引用 |
| 14 | `ht_inventory_change_log` | 无运行时 SQL 直接引用 |
| 15 | `ht_inventory_lock` | 无运行时 SQL 直接引用 |
| 16 | `ht_inventory_lock_item` | 无运行时 SQL 直接引用 |
| 17 | `ht_inventory_reconcile_record` | 无运行时 SQL 直接引用 |
| 18 | `ht_long_rent_bill` | 无运行时 SQL 直接引用 |
| 19 | `ht_long_rent_bill_detail` | 无运行时 SQL 直接引用 |
| 20 | `ht_long_rent_order` | 无运行时 SQL 直接引用 |
| 21 | `ht_long_rent_plan` | 无运行时 SQL 直接引用 |
| 22 | `ht_long_rent_renewal` | 无运行时 SQL 直接引用 |
| 23 | `ht_long_rent_termination` | 无运行时 SQL 直接引用 |
| 24 | `ht_member` | 无运行时 SQL 直接引用 |
| 25 | `ht_member_coupon` | 无运行时 SQL 直接引用 |
| 26 | `ht_member_level` | 无运行时 SQL 直接引用 |
| 27 | `ht_member_level_rule` | 无运行时 SQL 直接引用 |
| 28 | `ht_merchant` | 无运行时 SQL 直接引用 |
| 29 | `ht_merchant_account` | 无运行时 SQL 直接引用 |
| 30 | `ht_merchant_user` | 无运行时 SQL 直接引用 |
| 31 | `ht_message_consume_record` | 无运行时 SQL 直接引用 |
| 32 | `ht_message_send_record` | 无运行时 SQL 直接引用 |
| 33 | `ht_message_subscription` | 无运行时 SQL 直接引用 |
| 34 | `ht_message_task` | 无运行时 SQL 直接引用 |
| 35 | `ht_message_template` | 无运行时 SQL 直接引用 |
| 36 | `ht_order` | 无运行时 SQL 直接引用 |
| 37 | `ht_order_cancel` | 无运行时 SQL 直接引用 |
| 38 | `ht_order_checkin` | 无运行时 SQL 直接引用 |
| 39 | `ht_order_checkout` | 无运行时 SQL 直接引用 |
| 40 | `ht_order_discount_allocation` | 无运行时 SQL 直接引用 |
| 41 | `ht_order_item` | 无运行时 SQL 直接引用 |
| 42 | `ht_order_room` | 无运行时 SQL 直接引用 |
| 43 | `ht_order_room_change` | 无运行时 SQL 直接引用 |
| 44 | `ht_order_room_guest` | 无运行时 SQL 直接引用 |
| 45 | `ht_order_status_log` | 无运行时 SQL 直接引用 |
| 46 | `ht_payment_order` | 无运行时 SQL 直接引用 |
| 47 | `ht_payment_transaction` | 无运行时 SQL 直接引用 |
| 48 | `ht_physical_room` | 无运行时 SQL 直接引用 |
| 49 | `ht_refund_order` | 无运行时 SQL 直接引用 |
| 50 | `ht_room_image` | 无运行时 SQL 直接引用 |
| 51 | `ht_room_occupancy` | 无运行时 SQL 直接引用 |
| 52 | `ht_room_price_rule` | 无运行时 SQL 直接引用 |
| 53 | `ht_room_resource_lock` | 无运行时 SQL 直接引用 |
| 54 | `ht_room_type` | 无运行时 SQL 直接引用 |
| 55 | `ht_room_type_day_inventory` | 无运行时 SQL 直接引用 |
| 56 | `ht_room_type_facility` | 无运行时 SQL 直接引用 |
| 57 | `ht_room_type_sale_config` | 无运行时 SQL 直接引用 |
| 58 | `ht_room_type_time_inventory` | 无运行时 SQL 直接引用 |
| 59 | `ht_settlement_detail` | 无运行时 SQL 直接引用 |
| 60 | `ht_settlement_order` | 无运行时 SQL 直接引用 |
| 61 | `ht_store` | 无运行时 SQL 直接引用 |
| 62 | `ht_store_business_config` | 无运行时 SQL 直接引用 |
| 63 | `ht_store_user` | 无运行时 SQL 直接引用 |
| 64 | `ht_trade_reconcile_record` | 无运行时 SQL 直接引用 |
| 65 | `ht_withdrawal_order` | 无运行时 SQL 直接引用 |

说明：无运行时 SQL 直接引用的表表示当前服务尚未实现对应业务查询；表已纳入 `TenantTableCatalog`，未来接入必须经过 `TenantJdbcTemplate` 或 MyBatis `TenantSqlInterceptor`。

## 3. 目录外表引用

| 文件 | 表 | 归类 |
|---|---|---|
| `backend/hotel-services/hotel-platform/src/main/java/com/ruoyi/hotel/platform/repository/PlatformOutboxRepository.java` | `ht_event_outbox` | EXCEPTION |

## 4. 特殊 SQL 人工评审清单

- `PlatformMembershipRepository`：平台登录 Membership/角色/权限查询与平台跨租户只读摘要；按 m05349 作为平台内部受控例外，直接使用 Spring `JdbcTemplate`。其中状态/角色写入均带 `tenant_id` 或由平台 SERVICE-only 入口调用；须由平台服务鉴权与审计保护，禁止被普通租户查询复用。
- `PlatformOutboxRepository`：9 个 schema 的 `ht_event_outbox` 由平台内部 Outbox 扫描/发布读取，作为平台内部受控例外；不面向租户请求。
- `AuditService`（hotel-ops）：内部 `POST /internal/audit/events` 的审计落库，经过 SERVICE + `aud=hotel-ops` 验签；tenant_id 为空时要求 `detail.tenantIdReason`，写入成功后由服务审计链负责。
- `TenantRoleRepository`：`HT_TENANT_ROLE`/`HT_TENANT_ROLE_PERMISSION` 查询显式带 `WHERE ... tenant_id = ?`，由 `TenantJdbcTemplate` 先经 `TenantSqlGuard` 校验再校验参数值。
- MyBatis Mapper/XML：当前 `backend/hotel-services` 无 Mapper XML 或 `@Mapper` 酒店业务查询；已装配 `TenantSqlInterceptor`，未来 Mapper 也受同一守卫约束；无嵌套 SQL/动态 SQL 例外需要登记。
- `ht_message_template`：共享模板读取必须写成 `(tenant_id = ? OR tenant_id = 0)` 并绑定当前上下文参数；禁止裸 `tenant_id = 0` 读取或放宽写入。

## 5. 结论

- 通过：65 张租户业务表全部进入目录，未发现未受控的运行时酒店表 SQL。
