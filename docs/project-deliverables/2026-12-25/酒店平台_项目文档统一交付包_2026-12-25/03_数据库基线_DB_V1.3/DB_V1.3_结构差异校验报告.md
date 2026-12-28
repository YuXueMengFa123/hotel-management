# DB V1.3 数据库结构差异校验报告（增量DDL）

## 1. 输入基线

- DB V1.2.2 数据库设计说明书：`酒店平台_DB_V1.2.2_数据库设计说明书(1).md`
- DB V1.2.2 全量建表DDL：`酒店平台_DB_V1.2.2_全量建表DDL(1).sql`
- DB V1.2.2 DDL差异校验报告：`酒店平台_DB_V1.2.2_DDL差异校验报告.md`
- 架构依据：已批准的 HLD V1.1
- 本报告只描述 V1.3 相对 V1.2.2 的增量结构，不声称已经在真实 MySQL 实例执行验证。

## 2. 基线解析结果

| 项目 | 数量 |
|---|---:|
| 原有业务表 | 68 |
| 原有 Outbox 模板定义 | 1 |
| 原有业务 Schema | 9 |
| V1.3 新增租户表 | 5 |
| V1.3 增加 tenant_id 的业务表 | 65 |
| 其中 tenant_id NOT NULL | 58 |
| 其中 tenant_id 可空（平台/回调/消息/运维特殊场景） | 7 |
| 不增加 tenant_id 的全局业务表 | 3 |
| Outbox 物理部署实例 | 9 |

V1.3 酒店自建业务表：68 + 5 = 73 张；加九个本地 Outbox 物理实例后为 82 个物理表实例。若依系统字典表仍不计入。

## 3. 不增加 tenant_id 的全局表

| 表 | 原因 |
|---|---|
| `ht_platform_config` | 平台级全局配置 |
| `ht_city` | 公共行政区划 |
| `ht_room_facility` | 平台统一设施字典；若后续需要租户自定义设施，应另建租户扩展表，不改变此表全局属性 |

## 4. 租户业务表字段改造清单


### hotel_merchant（5 张）

`ht_merchant`, `ht_store`, `ht_store_business_config`, `ht_merchant_user`, `ht_store_user`

### hotel_product（9 张）

`ht_room_type`, `ht_physical_room`, `ht_room_type_facility`, `ht_room_image`, `ht_room_price_rule`, `ht_hourly_package`, `ht_hourly_price_rule`, `ht_long_rent_plan`, `ht_room_type_sale_config`

### hotel_inventory（8 张）

`ht_room_type_day_inventory`, `ht_room_type_time_inventory`, `ht_inventory_lock`, `ht_inventory_lock_item`, `ht_inventory_change_log`, `ht_room_resource_lock`, `ht_room_occupancy`, `ht_inventory_reconcile_record`

### hotel_order（15 张）

`ht_order`, `ht_order_item`, `ht_order_room`, `ht_guest`, `ht_order_room_guest`, `ht_order_status_log`, `ht_order_cancel`, `ht_order_checkin`, `ht_order_checkout`, `ht_order_room_change`, `ht_long_rent_order`, `ht_long_rent_bill`, `ht_long_rent_bill_detail`, `ht_long_rent_renewal`, `ht_long_rent_termination`

### hotel_trade（12 张）

`ht_payment_order`, `ht_payment_transaction`, `ht_refund_order`, `ht_callback_record`, `ht_merchant_account`, `ht_account_ledger`, `ht_commission_rule`, `ht_commission_detail`, `ht_settlement_order`, `ht_settlement_detail`, `ht_withdrawal_order`, `ht_trade_reconcile_record`

### hotel_member（8 张）

`ht_member`, `ht_member_level`, `ht_member_level_rule`, `ht_coupon_template`, `ht_member_coupon`, `ht_coupon_receive_record`, `ht_coupon_use_record`, `ht_order_discount_allocation`

### hotel_message（5 张）

`ht_message_template`, `ht_message_send_record`, `ht_message_subscription`, `ht_message_consume_record`, `ht_message_task`

### hotel_ops（3 张）

`ht_business_audit_log`, `ht_business_task`, `ht_data_export_record`


## 5. Outbox 修订

九个 Schema 各自的 `ht_event_outbox` 增加：
- `tenant_id BIGINT NULL`
- `merchant_id BIGINT NULL`
- `store_id BIGINT NULL`
- `operator_id BIGINT NULL`
- `trace_id VARCHAR(128) NULL`
- 索引 `idx_tenant_publish(tenant_id, publish_status, next_retry_time)`

Outbox上下文字段允许为空，是为了兼容平台级事件及尚未完成业务对象关联的事件；租户业务事件发布前必须由生产者校验租户上下文。

## 6. 索引策略

结构扩展阶段为所有65张租户业务表先以可空方式增加 `tenant_id`，并添加 `idx_tenant_id(tenant_id)`，提供通用租户过滤索引。完成数据回填后，再对58张必须归属租户的表收紧为 NOT NULL。原有主键、唯一索引及业务索引保持不变。

注意：该策略是保守的第一阶段隔离索引，不代表所有查询都应只依赖单列索引。后续应基于API查询清单、慢SQL和EXPLAIN结果，对高频访问表补充 `(tenant_id, merchant_id, store_id, business_time/status)` 等组合索引；不得在没有查询依据时机械重写原唯一约束。

## 7. 数据迁移前置条件

本DDL只负责结构升级，不自动回填历史数据。执行数据回填前必须准备并审核：

1. `merchant_id -> tenant_id` 映射清单。
2. 每个历史租户的租户管理员 `sys_user_id` 映射；不能从员工列表中擅自推定第一名员工为管理员。
3. 订单、交易、会员、消息、审计等表的归属链路校验。
4. 对无商户/门店直接字段的子表，依据父表关联回填，不得依据用户输入的tenant_id。
5. 无法唯一确定租户的记录进入隔离异常清单，禁止默认归入某个租户。

## 8. 关键结构审查说明

- `ht_room_type_facility`、`ht_room_image` 等关联/子表虽然可从父表推导租户，但仍存储 `tenant_id`，以支持直接过滤；写入时必须验证其与父房型租户一致。
- `ht_guest` 属于租户内住客资料，避免跨租户共享住客个人资料。
- `ht_message_template`、`ht_message_consume_record`、`ht_message_task`、`ht_business_audit_log`、`ht_business_task`、`ht_data_export_record`、`ht_callback_record` 的 tenant_id 在结构上允许NULL，用于平台级或未完成归属映射的场景。业务租户数据写入后仍必须填充tenant_id；NULL不构成授权豁免。
- 商户编号、支付单号、订单号等原全局唯一约束暂不改为租户内唯一，避免破坏既有编号及幂等语义。
- 不建立跨Schema外键；跨服务归属通过事件及服务接口校验。

## 9. 验收限制

当前完成的是静态DDL解析和分阶段增量脚本生成，不等同于MySQL 8.0真实执行验证。正式冻结前还需：
1. 在与生产版本一致的MySQL 8.0测试实例执行基线DDL及 `DB_V1.3_01_结构扩展DDL.sql`。
2. 对所有表执行 `SHOW CREATE TABLE` 导出。
3. 比较V1.2.2原字段、类型、长度、可空性、默认值、主键、唯一索引及原普通索引，确认未被删除或改写。
4. 完成历史数据回填后执行零NULL检查，再执行 `DB_V1.3_03_NOT_NULL约束收紧DDL.sql`；该脚本同样为一次性迁移脚本，不支持直接重复执行。
5. 完成历史数据回填脚本、校验SQL、回滚/恢复演练。
6. API层、消息消费者、定时任务和缓存Key的tenant_id上下文改造通过集成测试。

**结论：** 本增量DDL覆盖了从当前V1.2.2文件解析得到的68张业务表及1份Outbox模板；租户字段按上述规则新增，原业务字段和约束未在脚本中主动修改。数据库运行时校验与历史数据迁移仍是正式冻结前置门禁。


## 10. 分阶段升级脚本

- `DB_V1.3_01_结构扩展DDL.sql`：创建五张租户表；为65张租户业务表先增加可空tenant_id；扩展九张本地Outbox。
- Phase 2（尚未生成）：依据实际商户映射、租户管理员映射和父子业务关系执行历史数据回填。该阶段不能凭空生成有效管理员归属，必须由业务方提供映射。
- `DB_V1.3_03_NOT_NULL约束收紧DDL.sql`：仅在58张必填租户表回填完成、NULL数量全部为0后执行。
