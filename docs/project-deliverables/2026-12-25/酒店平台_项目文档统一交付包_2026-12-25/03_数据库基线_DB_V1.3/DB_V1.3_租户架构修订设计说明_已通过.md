# 归档说明

> 本文件为项目负责人 2026-12-29 确认口径下，从项目评审对话原文抽取的 **DB V1.3 已通过结构设计修订说明**；最终建表基线为同目录《酒店平台_DB_V1.3_全量建表DDL.sql》。

- 基础版本：DB V1.2.2（已被 DB V1.3 替代，不作为当前实施基线）。
- 设计正文：源 TXT 第 2810–3486 行；附录 A：源 TXT 第 3496–3502 行的结构设计评审通过记录、第 3686–3689 行的全量 DDL 评审通过记录原文摘录。
- 源文件：D:\01_work\西安瑞骊戴斯精选温德姆酒店\06-小程序全功能系统\20261225-方案\多商户酒店管理与预订平台.txt
- SHA-256：ca9d1dd72c3c64248ee8139ef8a17eefa1e50723c902e82dd7ae0d7212040089。
- 编辑说明：仅依据批准记录将正文属性表及结尾的评审阶段状态/后续事项文字（源 TXT 第 2821、3484、3486 行）更新为归档生效状态；其余正文及附录原文未改写。源 TXT 第 3488–3494 行为评审时对话说明，不纳入设计正文。
- 权威性：如本设计说明与同目录全量 DDL 或 INIT-03 已批准的迁移差异（`database/migration/20261228_audit_log_tenant_nullable.sql`）不一致，以全量 DDL 及已批准迁移为准。
---

# 多商户酒店管理与预订平台

# 数据库设计说明书 DB V1.3

## 租户架构修订稿

| 文档属性 | 内容            |
| ---- | ------------- |
| 文档编号 | HOTEL-DB-001  |
| 文档版本 | V1.3          |
| 编制日期 | 2026-12-24    |
| 文档状态 | 已通过结构设计评审；最终建表基线为配套全量 DDL（见附录 A） |
| 基础版本 | DB V1.2.2     |
| 架构依据 | HLD V1.1（已批准） |
| 数据库  | MySQL 8.0     |
| 存储引擎 | InnoDB        |
| 字符集  | utf8mb4       |

---

# 第一章 版本说明

## 1.1 修订目标

本版本在 DB V1.2.2 冻结结构基础上，增加 Tenant（租户）层级，形成：

平台 → 租户 → 商户 → 门店 → 房型 → 实体房间

需要实现：

1. 一个租户拥有多个商户。
2. 一个商户拥有多个门店。
3. 一个用户可以加入多个租户。
4. 同一用户在不同租户中具有不同角色及数据权限。
5. 租户管理员默认管理本租户下全部商户。
6. 单体酒店经营者自动获得默认租户和默认商户。
7. 租户间数据隔离。
8. 历史商户及其业务数据迁移至租户体系。
9. 业务事件、缓存、审计和异步任务均能够识别租户上下文。

## 1.2 版本边界

本次属于增量数据库修订，不重新设计既有酒店业务模型。

继续保留：

- 原有九个业务 Schema。
- 原有 68 张酒店业务表。
- 九个 Schema 各自部署本地 Outbox。
- 若依 `sys_dict_type`、`sys_dict_data` 字典表复用方案。
- 原有订单、库存、交易、长租、会员及结算业务模型。

DB V1.2.2 不修改，所有新增字段、索引、表结构和数据迁移均归入 V1.3。

## 1.3 版本修订原则

1. 新增租户主数据及租户成员关系。
2. 租户业务表增加 `tenant_id`。
3. 全局公共基础数据不强制增加 `tenant_id`。
4. 租户范围内的唯一约束和查询索引按实际业务调整。
5. 不建立跨 Schema 外键。
6. 不改变既有业务字段含义及业务状态机。
7. 不以增加 `tenant_id` 为由重复建设已有商户、门店关系。

---

# 第二章 Schema 规划调整

原有九个 Schema 保持不变。

| Schema          | 所属服务   | V1.3调整          |
| --------------- | ------ | --------------- |
| hotel_platform  | 平台服务   | 新增租户、成员、租户角色相关表 |
| hotel_merchant  | 商户服务   | 商户归属租户，门店增加租户标识 |
| hotel_product   | 产品服务   | 产品业务数据增加租户标识    |
| hotel_inventory | 库存服务   | 库存业务数据增加租户标识    |
| hotel_order     | 订单服务   | 订单及住客业务数据增加租户标识 |
| hotel_trade     | 交易服务   | 交易、结算业务数据增加租户标识 |
| hotel_member    | 会员营销服务 | 会员及营销数据增加租户标识   |
| hotel_message   | 消息服务   | 消息及任务支持租户上下文    |
| hotel_ops       | 运维运营服务 | 审计、任务、导出支持租户上下文 |

新增平台服务表建议：

| 表名                        | 说明       |
| ------------------------- | -------- |
| ht_tenant                 | 租户主表     |
| ht_tenant_membership      | 用户租户成员关系 |
| ht_tenant_role            | 租户角色     |
| ht_tenant_role_permission | 租户角色权限   |
| ht_tenant_membership_role | 用户租户角色关联 |

因此，酒店自建业务表由原 68 张增加至 73 张。

九张本地 Outbox 仍然按原方案部署，若依系统表不纳入酒店自建表统计。

---

# 第三章 租户核心数据模型

## 3.1 租户主表 ht_tenant

Schema：`hotel_platform`

用途：保存 SaaS 租户基础信息、租户状态及初始化状态。

```
CREATE TABLE ht_tenant (
    id BIGINT NOT NULL COMMENT '租户主键ID',
    tenant_no VARCHAR(32) NOT NULL COMMENT '租户编号',
    tenant_name VARCHAR(128) NOT NULL COMMENT '租户名称',
    tenant_type VARCHAR(20) NOT NULL COMMENT '租户类型：GROUP-集团租户；SINGLE-单体租户',
    tenant_status VARCHAR(20) NOT NULL DEFAULT 'PENDING'
        COMMENT '租户状态：PENDING-待初始化；ACTIVE-正常；SUSPENDED-已停用；CLOSED-已关闭',
    init_status VARCHAR(24) NOT NULL DEFAULT 'PENDING'
        COMMENT '初始化状态：PENDING、PROCESSING、SUCCESS、FAILED',
    default_merchant_id BIGINT DEFAULT NULL COMMENT '默认商户ID，单体租户使用',
    contact_name VARCHAR(64) DEFAULT NULL COMMENT '联系人姓名',
    contact_phone VARCHAR(32) DEFAULT NULL COMMENT '联系人电话',
    expire_time DATETIME(3) DEFAULT NULL COMMENT '租户服务到期时间（UTC）',
    remark VARCHAR(500) DEFAULT NULL COMMENT '备注',
    version BIGINT NOT NULL DEFAULT 0 COMMENT '乐观锁版本',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    update_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
        ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间（UTC）',
    PRIMARY KEY (id),
    UNIQUE KEY uk_tenant_no (tenant_no),
    KEY idx_tenant_status (tenant_status),
    KEY idx_init_status (init_status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci COMMENT='租户主表';
```

说明：

- `GROUP`：集团或多商户客户。
- `SINGLE`：单体经营者。
- 单体租户自动创建默认商户。
- `default_merchant_id` 不建立跨 Schema 外键。
- `init_status` 用于异步初始化及故障恢复。

## 3.2 用户租户成员表 ht_tenant_membership

Schema：`hotel_platform`

用途：记录用户加入租户的成员关系。

```
CREATE TABLE ht_tenant_membership (
    id BIGINT NOT NULL COMMENT '成员关系主键ID',
    tenant_id BIGINT NOT NULL COMMENT '所属租户ID',
    sys_user_id BIGINT NOT NULL COMMENT '若依系统用户ID',
    membership_status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE'
        COMMENT '成员状态：INVITED、ACTIVE、DISABLED、QUIT',
    is_owner TINYINT NOT NULL DEFAULT 0 COMMENT '是否租户创建人',
    joined_time DATETIME(3) DEFAULT NULL COMMENT '加入时间（UTC）',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    update_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
        ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间（UTC）',
    PRIMARY KEY (id),
    UNIQUE KEY uk_tenant_user (tenant_id, sys_user_id),
    KEY idx_user_status (sys_user_id, membership_status),
    KEY idx_tenant_status (tenant_id, membership_status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci COMMENT='用户租户成员关系';
```

约束：

- 同一用户在同一租户只能有一条有效成员关系。
- 同一用户可以加入多个租户。
- 用户切换租户时，服务端必须重新验证成员关系。
- 成员关系停用后，不允许继续使用该租户上下文访问业务数据。

## 3.3 租户角色表 ht_tenant_role

Schema：`hotel_platform`

用途：定义租户范围内的角色。

```
CREATE TABLE ht_tenant_role (
    id BIGINT NOT NULL COMMENT '角色主键ID',
    tenant_id BIGINT NOT NULL COMMENT '所属租户ID',
    role_code VARCHAR(64) NOT NULL COMMENT '角色编码',
    role_name VARCHAR(64) NOT NULL COMMENT '角色名称',
    data_scope_type VARCHAR(24) NOT NULL DEFAULT 'ALL_MERCHANT'
        COMMENT '数据范围：ALL_MERCHANT、ASSIGNED_MERCHANT、ASSIGNED_STORE',
    is_system TINYINT NOT NULL DEFAULT 0 COMMENT '是否系统预置角色',
    status TINYINT NOT NULL DEFAULT 1 COMMENT '状态：0-禁用；1-启用',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    update_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
        ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间（UTC）',
    PRIMARY KEY (id),
    UNIQUE KEY uk_tenant_role_code (tenant_id, role_code),
    KEY idx_tenant_status (tenant_id, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci COMMENT='租户角色';
```

## 3.4 租户角色权限表 ht_tenant_role_permission

Schema：`hotel_platform`

用途：保存租户角色所拥有的权限编码。

```
CREATE TABLE ht_tenant_role_permission (
    id BIGINT NOT NULL COMMENT '主键ID',
    tenant_id BIGINT NOT NULL COMMENT '所属租户ID',
    role_id BIGINT NOT NULL COMMENT '租户角色ID',
    permission_code VARCHAR(128) NOT NULL COMMENT '权限编码',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    PRIMARY KEY (id),
    UNIQUE KEY uk_role_permission (role_id, permission_code),
    KEY idx_tenant_role (tenant_id, role_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci COMMENT='租户角色权限';
```

权限编码由平台统一定义，角色权限数据由平台服务维护。

## 3.5 用户租户角色关联表 ht_tenant_membership_role

Schema：`hotel_platform`

用途：实现一个用户在同一租户中拥有一个或多个角色。

```
CREATE TABLE ht_tenant_membership_role (
    id BIGINT NOT NULL COMMENT '主键ID',
    tenant_id BIGINT NOT NULL COMMENT '所属租户ID',
    membership_id BIGINT NOT NULL COMMENT '租户成员关系ID',
    role_id BIGINT NOT NULL COMMENT '租户角色ID',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    PRIMARY KEY (id),
    UNIQUE KEY uk_membership_role (membership_id, role_id),
    KEY idx_tenant_role (tenant_id, role_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci COMMENT='用户租户角色关联';
```

成员、角色及权限的归属关系由平台服务校验，不通过前端传入的角色 ID 直接授权。

---

# 第四章 租户字段改造原则

## 4.1 字段规范

租户业务表统一增加：

```
tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户级数据隔离'
```

已有历史数据迁移完成后，租户业务数据原则上不允许 `tenant_id` 为空。

例外：

- 平台全局数据。
- 平台级公共模板。
- 平台级任务和平台操作审计记录。
- 无租户归属的系统级事件。

上述场景允许 `tenant_id` 为空，但必须明确记录其平台级属性，不能将空值作为绕过租户校验的手段。

## 4.2 不增加 tenant_id 的全局公共表

以下表保持全局公共数据属性：

| Schema         | 表名                 | 原因     |
| -------------- | ------------------ | ------ |
| hotel_platform | ht_platform_config | 平台全局配置 |
| hotel_platform | ht_city            | 公共行政区划 |
| hotel_product  | ht_room_facility   | 公共设施字典 |

这些表不应被某个租户独占或修改为租户私有数据。

## 4.3 增加 tenant_id 的业务表

### 商户服务 hotel_merchant

| 表名                       | tenant_id | 说明         |
| ------------------------ | --------- | ---------- |
| ht_merchant              | 是         | 商户直接归属租户   |
| ht_store                 | 是         | 门店直接归属租户   |
| ht_store_business_config | 是         | 门店配置归属租户   |
| ht_merchant_user         | 是         | 商户员工关系归属租户 |
| ht_store_user            | 是         | 门店员工授权归属租户 |

### 产品服务 hotel_product

| 表名                       | tenant_id | 说明      |
| ------------------------ | --------- | ------- |
| ht_room_type             | 是         | 房型      |
| ht_physical_room         | 是         | 实体房间    |
| ht_room_type_facility    | 是         | 房型设施关系  |
| ht_room_image            | 是         | 房型图片    |
| ht_room_price_rule       | 是         | 房价规则    |
| ht_hourly_package        | 是         | 钟点房套餐   |
| ht_hourly_price_rule     | 是         | 钟点房价格规则 |
| ht_long_rent_plan        | 是         | 长租方案    |
| ht_room_type_sale_config | 是         | 房型销售配置  |

### 库存服务 hotel_inventory

| 表名                            | tenant_id |
| ----------------------------- | --------- |
| ht_room_type_day_inventory    | 是         |
| ht_room_type_time_inventory   | 是         |
| ht_inventory_lock             | 是         |
| ht_inventory_lock_item        | 是         |
| ht_inventory_change_log       | 是         |
| ht_room_occupancy             | 是         |
| ht_room_resource_lock         | 是         |
| ht_inventory_reconcile_record | 是         |

### 订单服务 hotel_order

| 表名                       | tenant_id |
| ------------------------ | --------- |
| ht_order                 | 是         |
| ht_order_item            | 是         |
| ht_order_room            | 是         |
| ht_guest                 | 是         |
| ht_order_room_guest      | 是         |
| ht_order_status_log      | 是         |
| ht_order_cancel          | 是         |
| ht_order_checkin         | 是         |
| ht_order_checkout        | 是         |
| ht_order_room_change     | 是         |
| ht_long_rent_order       | 是         |
| ht_long_rent_bill        | 是         |
| ht_long_rent_bill_detail | 是         |
| ht_long_rent_renewal     | 是         |
| ht_long_rent_termination | 是         |

### 交易服务 hotel_trade

| 表名                        | tenant_id |
| ------------------------- | --------- |
| ht_payment_order          | 是         |
| ht_payment_transaction    | 是         |
| ht_refund_order           | 是         |
| ht_callback_record        | 是         |
| ht_merchant_account       | 是         |
| ht_account_ledger         | 是         |
| ht_commission_rule        | 是         |
| ht_commission_detail      | 是         |
| ht_settlement_order       | 是         |
| ht_settlement_detail      | 是         |
| ht_withdrawal_order       | 是         |
| ht_trade_reconcile_record | 是         |

### 会员营销服务 hotel_member

| 表名                           | tenant_id |
| ---------------------------- | --------- |
| ht_member                    | 是         |
| ht_member_level              | 是         |
| ht_member_level_rule         | 是         |
| ht_coupon_template           | 是         |
| ht_member_coupon             | 是         |
| ht_coupon_receive_record     | 是         |
| ht_coupon_use_record         | 是         |
| ht_order_discount_allocation | 是         |

### 消息服务 hotel_message

| 表名                        | tenant_id | 说明            |
| ------------------------- | --------- | ------------- |
| ht_message_template       | 是，允许 NULL | NULL 表示平台公共模板 |
| ht_message_send_record    | 是         | 租户消息发送记录      |
| ht_message_subscription   | 是         | 租户消息订阅        |
| ht_message_consume_record | 是，允许 NULL | 平台级事件可为空      |
| ht_message_task           | 是，允许 NULL | 平台级任务可为空      |

### 运维运营服务 hotel_ops

| 表名                    | tenant_id | 说明                  |
| --------------------- | --------- | ------------------- |
| ht_business_audit_log | 是，允许 NULL | 平台操作可为空             |
| ht_business_task      | 是，允许 NULL | 平台级任务可为空            |
| ht_data_export_record | 是         | 导出任务必须绑定租户或明确的平台级任务 |

### Outbox

九个 Schema 中的 `ht_event_outbox` 均增加：

- `tenant_id`
- `merchant_id`
- `store_id`
- `operator_id`
- `trace_id`

其中租户及商户、门店上下文根据事件实际归属允许为空。

---

# 第五章 索引及唯一约束调整

## 5.1 基本原则

新增 `tenant_id` 后，不能只增加字段而忽略原有索引。

所有租户业务查询必须能够通过租户维度进行过滤。

需要重点检查：

1. 租户内唯一编号。
2. 商户、门店、房型等层级关系。
3. 租户维度列表查询。
4. 租户维度统计查询。
5. 高频订单、库存、交易查询。
6. 异步任务及审计查询。

## 5.2 索引调整示例

原门店查询：

```
KEY idx_merchant_status (merchant_id, store_status)
```

建议调整为：

```
KEY idx_tenant_merchant_status
    (tenant_id, merchant_id, store_status)
```

原订单查询：

```
KEY idx_merchant_store_time
    (merchant_id, store_id, create_time)
```

建议调整为：

```
KEY idx_tenant_merchant_store_time
    (tenant_id, merchant_id, store_id, create_time)
```

原库存查询：

```
KEY idx_merchant_store_date
    (merchant_id, store_id, inventory_date)
```

建议调整为：

```
KEY idx_tenant_store_date
    (tenant_id, store_id, inventory_date)
```

上述为调整方向，最终索引名称、字段顺序及是否保留原索引，应以查询计划和逐表 DDL 差异评审为准。

## 5.3 唯一约束处理原则

不能简单地将所有唯一索引改为包含 `tenant_id`。

需要区分：

- 全平台全局唯一编号：继续保持全局唯一。
- 租户内部唯一编号：唯一约束增加 `tenant_id`。
- 商户内部唯一编号：保留商户维度，并增加租户一致性校验。
- 门店内部唯一编号：保留门店或商户维度。
- 幂等键：根据业务幂等范围判断是否需要租户维度。

例如：

`ht_merchant.merchant_no` 当前为全局唯一，若编号生成规则保持全局唯一，则无需改变原唯一约束。

`ht_store` 的门店编号仍以商户为作用域，但必须保证 `tenant_id` 与 `merchant_id` 所属关系一致。

---

# 第六章 数据一致性与租户隔离

## 6.1 层级关系校验

所有新增和修改业务数据时，必须验证：

- 商户属于当前租户。
- 门店属于指定商户及当前租户。
- 房型属于指定门店及当前租户。
- 订单属于指定门店及当前租户。
- 交易数据属于对应订单、商户及当前租户。

不能仅根据请求中传入的 `tenant_id` 判断权限。

## 6.2 冗余字段一致性

业务表同时保存 `tenant_id`、`merchant_id`、`store_id` 时：

- `tenant_id` 为当前租户隔离主维度。
- `merchant_id` 为商户归属维度。
- `store_id` 为门店归属维度。

三个字段必须保持层级一致。

跨服务关联通过服务接口或可靠业务事件验证，不建立跨 Schema 外键。

## 6.3 Outbox 事件

事件至少携带：

- eventId
- eventType
- tenantId
- merchantId
- storeId
- operatorId
- traceId
- occurredAt
- payload

本地业务事务和 Outbox 写入保持同库提交。

## 6.4 缓存

租户业务缓存 Key 必须包含 `tenant_id`。

例如：

```
hotel:tenant:{tenantId}:merchant:{merchantId}:detail
hotel:tenant:{tenantId}:store:{storeId}:detail
hotel:tenant:{tenantId}:inventory:{storeId}:{roomTypeId}
```

不得使用不含租户维度的业务缓存 Key 共享租户数据。

---

# 第七章 历史数据迁移

## 7.1 迁移目标

将 DB V1.2.2 已存在的商户及其全部业务数据纳入租户体系。

## 7.2 历史租户映射

由于旧数据库没有 Tenant 层级，建议采用安全、可追溯的初始映射：

**一个历史商户默认创建一个 SINGLE 租户。**

例如：

| 原数据  | 迁移后  |
| ---- | ---- |
| 商户 A | 租户 A |
| 商户 B | 租户 B |
| 商户 C | 租户 C |

原商户及其门店、房型、订单、交易、会员等数据均归入对应租户。

后续若确认多个商户属于同一集团，可以通过受控迁移将多个租户合并至集团租户。

不得在没有明确集团归属依据的情况下自动合并历史商户。

## 7.3 数据回填顺序

1. 创建租户。
2. 创建租户管理员成员关系。
3. 为历史商户建立租户映射。
4. 回填 `ht_merchant.tenant_id`。
5. 回填 `ht_store.tenant_id`。
6. 按商户、门店关系回填产品及库存数据。
7. 按订单及交易关联关系回填订单、交易数据。
8. 回填会员、消息及运维业务数据。
9. 回填九个 Schema 的 Outbox 租户上下文。
10. 执行数据一致性校验。

## 7.4 迁移验收

必须满足：

- 不存在未归属租户的有效商户。
- 不存在租户与商户关系不一致的门店。
- 不存在租户与门店关系不一致的订单。
- 交易数据可以追溯到正确租户。
- 会员、优惠券数据没有跨租户关联。
- 历史订单、退款、结算及账本金额不发生变化。
- 迁移前后核心业务记录数量一致。

---

# 第八章 默认租户及默认商户初始化

## 8.1 初始化流程

根据 HLD V1.1 已批准的异步编排方案：

1. 平台服务创建租户。
2. 平台服务创建租户管理员成员关系。
3. 平台服务创建默认租户角色及权限。
4. 平台服务将租户初始化状态设置为 PROCESSING。
5. 平台服务发布 TenantCreated 事件。
6. 商户服务消费事件并创建默认商户。
7. 商户服务发布 DefaultMerchantCreated 事件。
8. 平台服务更新默认商户 ID。
9. 平台服务将租户初始化状态更新为 SUCCESS。

## 8.2 幂等要求

- 每个租户只能初始化一次默认商户。
- 重复消费 TenantCreated 不得重复创建商户。
- 初始化失败必须可重试。
- 初始化过程不得出现租户已正常使用但默认商户尚未创建的状态。
- 初始化失败必须保留错误信息及可恢复状态。

---

# 第九章 DDL 变更实施要求

本版本最终实施时应提供：

1. 五张新增表的完整 DDL。
2. 68 张原有业务表的字段及索引变更 DDL。
3. 九张 Outbox 表的变更 DDL。
4. 历史数据租户映射和回填脚本。
5. 数据一致性校验 SQL。
6. 迁移前备份及回滚方案。
7. 数据库升级版本记录。

所有 DDL 必须经过以下核对：

- 字段名称、类型、长度。
- 可空性和默认值。
- 主键、唯一索引和普通索引。
- 原业务字段及业务约束是否保持。
- 租户字段是否正确添加。
- 是否存在跨租户唯一性冲突。
- 是否存在租户归属不一致。

不得直接在生产环境执行未经验证的全表结构变更。

---

# 第十章 评审事项

以下事项建议在最终 DDL 生成前确认。

| 编号       | 评审事项            | 建议方案                 |
| -------- | --------------- | -------------------- |
| DB13-001 | 历史商户租户映射        | 一个历史商户先创建一个单体租户      |
| DB13-002 | 租户角色模型          | 使用租户独立角色及成员角色关联表     |
| DB13-003 | 租户业务表 tenant_id | 按本稿逐表处理，公共全局表除外      |
| DB13-004 | 全局唯一编号          | 保留真正的全局唯一约束          |
| DB13-005 | 消息模板            | 支持平台公共模板及租户私有模板      |
| DB13-006 | Outbox          | 九个 Schema 均增加租户上下文字段 |
| DB13-007 | 数据迁移            | 先迁移租户主数据，再回填业务数据     |
| DB13-008 | 租户合并            | 一期不支持任意租户合并，保留受控迁移能力 |

---

# 第十一章 版本结论

DB V1.3 的目标不是推翻 DB V1.2.2，而是在其冻结业务模型上增加 Tenant 维度。

本稿提交评审后，待确认：

1. 五张新增租户相关表是否通过。
2. 68 张原业务表的租户字段分配是否通过。
3. 租户角色与权限关系是否通过。
4. 历史商户一对一创建单体租户的迁移方案是否通过。
5. Outbox 和消息模板的租户上下文处理是否通过。

**当前状态：DB V1.3 租户架构设计方案已评审通过；正式建表基线以同目录《酒店平台_DB_V1.3_全量建表DDL.sql》为准（最终 DDL 评审记录见附录 A）。**

本设计稿评审通过后，已整合完整业务表 DDL，完成字段、索引、约束与 DB V1.2.2 的逐项差异校验，并形成同目录所载的正式全量 DDL（其评审通过记录见附录 A）。

# 附录 A 批准记录（源 TXT 原文摘录）

> 以下为源对话原文摘录，未改写。

评审通过

收到，**DB V1.3 租户架构修订方案评审通过**。

本次批准的是 DB V1.3 的结构设计方案，正式确认五张租户相关表、租户字段改造原则、租户角色模型、历史数据迁移策略，以及九个 Schema 的 Outbox 租户上下文改造方向。

接下来进入数据库实施设计阶段：以 DB V1.2.2 为冻结基线，整合完整 DDL，逐表核对字段、索引、唯一约束和外键/关联约束，并形成迁移与回滚脚本。**在这一步完成前，DB V1.3 仍不标记为最终 DDL 冻结版。**

> 全量 DDL 后续评审记录（源 TXT 第 3686–3689 行）：

评审通过 进入下一步


DB V1.3 全新部署版评审通过，至此，需求、业务、架构、数据库等核心设计基线已经齐备。
