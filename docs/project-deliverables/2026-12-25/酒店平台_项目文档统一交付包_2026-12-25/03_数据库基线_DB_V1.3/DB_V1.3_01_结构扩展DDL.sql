-- DB V1.3 Phase 1: 结构扩展（先允许NULL，适用于已有数据的表）
-- 基线：DB V1.2.2
-- 执行前备份并在测试环境演练；不要跳过数据回填直接执行Phase 2。
SET NAMES utf8mb4;

USE hotel_platform;

-- ============================================================
-- DB V1.3 增量升级DDL：租户核心表
-- 执行前备份；在 hotel_platform Schema 执行
-- ============================================================
CREATE TABLE ht_tenant (
    id BIGINT NOT NULL COMMENT '租户主键ID',
    tenant_no VARCHAR(32) NOT NULL COMMENT '租户编号',
    tenant_name VARCHAR(128) NOT NULL COMMENT '租户名称',
    tenant_type VARCHAR(20) NOT NULL COMMENT '租户类型：GROUP-集团；SINGLE-单体',
    tenant_status VARCHAR(20) NOT NULL DEFAULT 'PENDING' COMMENT '租户状态：PENDING、ACTIVE、SUSPENDED、CLOSED',
    init_status VARCHAR(24) NOT NULL DEFAULT 'PENDING' COMMENT '初始化状态：PENDING、PROCESSING、SUCCESS、FAILED',
    default_merchant_id BIGINT DEFAULT NULL COMMENT '默认商户ID，单体租户使用',
    contact_name VARCHAR(64) DEFAULT NULL COMMENT '联系人姓名',
    contact_phone VARCHAR(32) DEFAULT NULL COMMENT '联系人电话',
    expire_time DATETIME(3) DEFAULT NULL COMMENT '租户服务到期时间（UTC）',
    remark VARCHAR(500) DEFAULT NULL COMMENT '备注',
    version BIGINT NOT NULL DEFAULT 0 COMMENT '乐观锁版本',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    update_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间（UTC）',
    PRIMARY KEY (id),
    UNIQUE KEY uk_tenant_no (tenant_no),
    KEY idx_tenant_status (tenant_status),
    KEY idx_init_status (init_status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='租户主表';

CREATE TABLE ht_tenant_membership (
    id BIGINT NOT NULL COMMENT '成员关系主键ID',
    tenant_id BIGINT NOT NULL COMMENT '所属租户ID',
    sys_user_id BIGINT NOT NULL COMMENT '若依系统用户ID',
    membership_status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE' COMMENT '成员状态：INVITED、ACTIVE、DISABLED、QUIT',
    is_owner TINYINT NOT NULL DEFAULT 0 COMMENT '是否租户创建人',
    joined_time DATETIME(3) DEFAULT NULL COMMENT '加入时间（UTC）',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    update_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间（UTC）',
    PRIMARY KEY (id),
    UNIQUE KEY uk_tenant_user (tenant_id, sys_user_id),
    KEY idx_user_status (sys_user_id, membership_status),
    KEY idx_tenant_status (tenant_id, membership_status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='用户租户成员关系';

CREATE TABLE ht_tenant_role (
    id BIGINT NOT NULL COMMENT '角色主键ID',
    tenant_id BIGINT NOT NULL COMMENT '所属租户ID',
    role_code VARCHAR(64) NOT NULL COMMENT '角色编码',
    role_name VARCHAR(64) NOT NULL COMMENT '角色名称',
    data_scope_type VARCHAR(24) NOT NULL DEFAULT 'ALL_MERCHANT' COMMENT '数据范围：ALL_MERCHANT、ASSIGNED_MERCHANT、ASSIGNED_STORE',
    is_system TINYINT NOT NULL DEFAULT 0 COMMENT '是否系统预置角色',
    status TINYINT NOT NULL DEFAULT 1 COMMENT '状态：0-禁用；1-启用',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    update_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间（UTC）',
    PRIMARY KEY (id),
    UNIQUE KEY uk_tenant_role_code (tenant_id, role_code),
    KEY idx_tenant_status (tenant_id, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='租户角色';

CREATE TABLE ht_tenant_role_permission (
    id BIGINT NOT NULL COMMENT '主键ID',
    tenant_id BIGINT NOT NULL COMMENT '所属租户ID',
    role_id BIGINT NOT NULL COMMENT '租户角色ID',
    permission_code VARCHAR(128) NOT NULL COMMENT '权限编码',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    PRIMARY KEY (id),
    UNIQUE KEY uk_tenant_role_permission (tenant_id, role_id, permission_code),
    KEY idx_tenant_role (tenant_id, role_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='租户角色权限';

CREATE TABLE ht_tenant_membership_role (
    id BIGINT NOT NULL COMMENT '主键ID',
    tenant_id BIGINT NOT NULL COMMENT '所属租户ID',
    membership_id BIGINT NOT NULL COMMENT '租户成员关系ID',
    role_id BIGINT NOT NULL COMMENT '租户角色ID',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    PRIMARY KEY (id),
    UNIQUE KEY uk_membership_role (membership_id, role_id),
    KEY idx_tenant_role (tenant_id, role_id),
    KEY idx_tenant_membership (tenant_id, membership_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='用户租户角色关联';


-- Schema: hotel_merchant
USE hotel_merchant;

ALTER TABLE ht_merchant
  ADD COLUMN tenant_id BIGINT DEFAULT NULL COMMENT '所属租户ID，用于租户级数据隔离',
  ADD KEY idx_tenant_id (tenant_id);

ALTER TABLE ht_store
  ADD COLUMN tenant_id BIGINT DEFAULT NULL COMMENT '所属租户ID，用于租户级数据隔离',
  ADD KEY idx_tenant_id (tenant_id);

ALTER TABLE ht_store_business_config
  ADD COLUMN tenant_id BIGINT DEFAULT NULL COMMENT '所属租户ID，用于租户级数据隔离',
  ADD KEY idx_tenant_id (tenant_id);

ALTER TABLE ht_merchant_user
  ADD COLUMN tenant_id BIGINT DEFAULT NULL COMMENT '所属租户ID，用于租户级数据隔离',
  ADD KEY idx_tenant_id (tenant_id);

ALTER TABLE ht_store_user
  ADD COLUMN tenant_id BIGINT DEFAULT NULL COMMENT '所属租户ID，用于租户级数据隔离',
  ADD KEY idx_tenant_id (tenant_id);

-- Schema: hotel_product
USE hotel_product;

ALTER TABLE ht_room_type
  ADD COLUMN tenant_id BIGINT DEFAULT NULL COMMENT '所属租户ID，用于租户级数据隔离',
  ADD KEY idx_tenant_id (tenant_id);

ALTER TABLE ht_physical_room
  ADD COLUMN tenant_id BIGINT DEFAULT NULL COMMENT '所属租户ID，用于租户级数据隔离',
  ADD KEY idx_tenant_id (tenant_id);

ALTER TABLE ht_room_type_facility
  ADD COLUMN tenant_id BIGINT DEFAULT NULL COMMENT '所属租户ID，用于租户级数据隔离',
  ADD KEY idx_tenant_id (tenant_id);

ALTER TABLE ht_room_image
  ADD COLUMN tenant_id BIGINT DEFAULT NULL COMMENT '所属租户ID，用于租户级数据隔离',
  ADD KEY idx_tenant_id (tenant_id);

ALTER TABLE ht_room_price_rule
  ADD COLUMN tenant_id BIGINT DEFAULT NULL COMMENT '所属租户ID，用于租户级数据隔离',
  ADD KEY idx_tenant_id (tenant_id);

ALTER TABLE ht_hourly_package
  ADD COLUMN tenant_id BIGINT DEFAULT NULL COMMENT '所属租户ID，用于租户级数据隔离',
  ADD KEY idx_tenant_id (tenant_id);

ALTER TABLE ht_hourly_price_rule
  ADD COLUMN tenant_id BIGINT DEFAULT NULL COMMENT '所属租户ID，用于租户级数据隔离',
  ADD KEY idx_tenant_id (tenant_id);

ALTER TABLE ht_long_rent_plan
  ADD COLUMN tenant_id BIGINT DEFAULT NULL COMMENT '所属租户ID，用于租户级数据隔离',
  ADD KEY idx_tenant_id (tenant_id);

ALTER TABLE ht_room_type_sale_config
  ADD COLUMN tenant_id BIGINT DEFAULT NULL COMMENT '所属租户ID，用于租户级数据隔离',
  ADD KEY idx_tenant_id (tenant_id);

-- Schema: hotel_inventory
USE hotel_inventory;

ALTER TABLE ht_room_type_day_inventory
  ADD COLUMN tenant_id BIGINT DEFAULT NULL COMMENT '所属租户ID，用于租户级数据隔离',
  ADD KEY idx_tenant_id (tenant_id);

ALTER TABLE ht_room_type_time_inventory
  ADD COLUMN tenant_id BIGINT DEFAULT NULL COMMENT '所属租户ID，用于租户级数据隔离',
  ADD KEY idx_tenant_id (tenant_id);

ALTER TABLE ht_inventory_lock
  ADD COLUMN tenant_id BIGINT DEFAULT NULL COMMENT '所属租户ID，用于租户级数据隔离',
  ADD KEY idx_tenant_id (tenant_id);

ALTER TABLE ht_inventory_lock_item
  ADD COLUMN tenant_id BIGINT DEFAULT NULL COMMENT '所属租户ID，用于租户级数据隔离',
  ADD KEY idx_tenant_id (tenant_id);

ALTER TABLE ht_inventory_change_log
  ADD COLUMN tenant_id BIGINT DEFAULT NULL COMMENT '所属租户ID，用于租户级数据隔离',
  ADD KEY idx_tenant_id (tenant_id);

ALTER TABLE ht_room_resource_lock
  ADD COLUMN tenant_id BIGINT DEFAULT NULL COMMENT '所属租户ID，用于租户级数据隔离',
  ADD KEY idx_tenant_id (tenant_id);

ALTER TABLE ht_room_occupancy
  ADD COLUMN tenant_id BIGINT DEFAULT NULL COMMENT '所属租户ID，用于租户级数据隔离',
  ADD KEY idx_tenant_id (tenant_id);

ALTER TABLE ht_inventory_reconcile_record
  ADD COLUMN tenant_id BIGINT DEFAULT NULL COMMENT '所属租户ID，用于租户级数据隔离',
  ADD KEY idx_tenant_id (tenant_id);

-- Schema: hotel_order
USE hotel_order;

ALTER TABLE ht_order
  ADD COLUMN tenant_id BIGINT DEFAULT NULL COMMENT '所属租户ID，用于租户级数据隔离',
  ADD KEY idx_tenant_id (tenant_id);

ALTER TABLE ht_order_item
  ADD COLUMN tenant_id BIGINT DEFAULT NULL COMMENT '所属租户ID，用于租户级数据隔离',
  ADD KEY idx_tenant_id (tenant_id);

ALTER TABLE ht_order_room
  ADD COLUMN tenant_id BIGINT DEFAULT NULL COMMENT '所属租户ID，用于租户级数据隔离',
  ADD KEY idx_tenant_id (tenant_id);

ALTER TABLE ht_guest
  ADD COLUMN tenant_id BIGINT DEFAULT NULL COMMENT '所属租户ID，用于租户级数据隔离',
  ADD KEY idx_tenant_id (tenant_id);

ALTER TABLE ht_order_room_guest
  ADD COLUMN tenant_id BIGINT DEFAULT NULL COMMENT '所属租户ID，用于租户级数据隔离',
  ADD KEY idx_tenant_id (tenant_id);

ALTER TABLE ht_order_status_log
  ADD COLUMN tenant_id BIGINT DEFAULT NULL COMMENT '所属租户ID，用于租户级数据隔离',
  ADD KEY idx_tenant_id (tenant_id);

ALTER TABLE ht_order_cancel
  ADD COLUMN tenant_id BIGINT DEFAULT NULL COMMENT '所属租户ID，用于租户级数据隔离',
  ADD KEY idx_tenant_id (tenant_id);

ALTER TABLE ht_order_checkin
  ADD COLUMN tenant_id BIGINT DEFAULT NULL COMMENT '所属租户ID，用于租户级数据隔离',
  ADD KEY idx_tenant_id (tenant_id);

ALTER TABLE ht_order_checkout
  ADD COLUMN tenant_id BIGINT DEFAULT NULL COMMENT '所属租户ID，用于租户级数据隔离',
  ADD KEY idx_tenant_id (tenant_id);

ALTER TABLE ht_order_room_change
  ADD COLUMN tenant_id BIGINT DEFAULT NULL COMMENT '所属租户ID，用于租户级数据隔离',
  ADD KEY idx_tenant_id (tenant_id);

ALTER TABLE ht_long_rent_order
  ADD COLUMN tenant_id BIGINT DEFAULT NULL COMMENT '所属租户ID，用于租户级数据隔离',
  ADD KEY idx_tenant_id (tenant_id);

ALTER TABLE ht_long_rent_bill
  ADD COLUMN tenant_id BIGINT DEFAULT NULL COMMENT '所属租户ID，用于租户级数据隔离',
  ADD KEY idx_tenant_id (tenant_id);

ALTER TABLE ht_long_rent_bill_detail
  ADD COLUMN tenant_id BIGINT DEFAULT NULL COMMENT '所属租户ID，用于租户级数据隔离',
  ADD KEY idx_tenant_id (tenant_id);

ALTER TABLE ht_long_rent_renewal
  ADD COLUMN tenant_id BIGINT DEFAULT NULL COMMENT '所属租户ID，用于租户级数据隔离',
  ADD KEY idx_tenant_id (tenant_id);

ALTER TABLE ht_long_rent_termination
  ADD COLUMN tenant_id BIGINT DEFAULT NULL COMMENT '所属租户ID，用于租户级数据隔离',
  ADD KEY idx_tenant_id (tenant_id);

-- Schema: hotel_trade
USE hotel_trade;

ALTER TABLE ht_payment_order
  ADD COLUMN tenant_id BIGINT DEFAULT NULL COMMENT '所属租户ID，用于租户级数据隔离',
  ADD KEY idx_tenant_id (tenant_id);

ALTER TABLE ht_payment_transaction
  ADD COLUMN tenant_id BIGINT DEFAULT NULL COMMENT '所属租户ID，用于租户级数据隔离',
  ADD KEY idx_tenant_id (tenant_id);

ALTER TABLE ht_refund_order
  ADD COLUMN tenant_id BIGINT DEFAULT NULL COMMENT '所属租户ID，用于租户级数据隔离',
  ADD KEY idx_tenant_id (tenant_id);

ALTER TABLE ht_callback_record
  ADD COLUMN tenant_id BIGINT DEFAULT NULL COMMENT '所属租户ID，用于租户级数据隔离',
  ADD KEY idx_tenant_id (tenant_id);

ALTER TABLE ht_merchant_account
  ADD COLUMN tenant_id BIGINT DEFAULT NULL COMMENT '所属租户ID，用于租户级数据隔离',
  ADD KEY idx_tenant_id (tenant_id);

ALTER TABLE ht_account_ledger
  ADD COLUMN tenant_id BIGINT DEFAULT NULL COMMENT '所属租户ID，用于租户级数据隔离',
  ADD KEY idx_tenant_id (tenant_id);

ALTER TABLE ht_commission_rule
  ADD COLUMN tenant_id BIGINT DEFAULT NULL COMMENT '所属租户ID，用于租户级数据隔离',
  ADD KEY idx_tenant_id (tenant_id);

ALTER TABLE ht_commission_detail
  ADD COLUMN tenant_id BIGINT DEFAULT NULL COMMENT '所属租户ID，用于租户级数据隔离',
  ADD KEY idx_tenant_id (tenant_id);

ALTER TABLE ht_settlement_order
  ADD COLUMN tenant_id BIGINT DEFAULT NULL COMMENT '所属租户ID，用于租户级数据隔离',
  ADD KEY idx_tenant_id (tenant_id);

ALTER TABLE ht_settlement_detail
  ADD COLUMN tenant_id BIGINT DEFAULT NULL COMMENT '所属租户ID，用于租户级数据隔离',
  ADD KEY idx_tenant_id (tenant_id);

ALTER TABLE ht_withdrawal_order
  ADD COLUMN tenant_id BIGINT DEFAULT NULL COMMENT '所属租户ID，用于租户级数据隔离',
  ADD KEY idx_tenant_id (tenant_id);

ALTER TABLE ht_trade_reconcile_record
  ADD COLUMN tenant_id BIGINT DEFAULT NULL COMMENT '所属租户ID，用于租户级数据隔离',
  ADD KEY idx_tenant_id (tenant_id);

-- Schema: hotel_member
USE hotel_member;

ALTER TABLE ht_member
  ADD COLUMN tenant_id BIGINT DEFAULT NULL COMMENT '所属租户ID，用于租户级数据隔离',
  ADD KEY idx_tenant_id (tenant_id);

ALTER TABLE ht_member_level
  ADD COLUMN tenant_id BIGINT DEFAULT NULL COMMENT '所属租户ID，用于租户级数据隔离',
  ADD KEY idx_tenant_id (tenant_id);

ALTER TABLE ht_member_level_rule
  ADD COLUMN tenant_id BIGINT DEFAULT NULL COMMENT '所属租户ID，用于租户级数据隔离',
  ADD KEY idx_tenant_id (tenant_id);

ALTER TABLE ht_coupon_template
  ADD COLUMN tenant_id BIGINT DEFAULT NULL COMMENT '所属租户ID，用于租户级数据隔离',
  ADD KEY idx_tenant_id (tenant_id);

ALTER TABLE ht_member_coupon
  ADD COLUMN tenant_id BIGINT DEFAULT NULL COMMENT '所属租户ID，用于租户级数据隔离',
  ADD KEY idx_tenant_id (tenant_id);

ALTER TABLE ht_coupon_receive_record
  ADD COLUMN tenant_id BIGINT DEFAULT NULL COMMENT '所属租户ID，用于租户级数据隔离',
  ADD KEY idx_tenant_id (tenant_id);

ALTER TABLE ht_coupon_use_record
  ADD COLUMN tenant_id BIGINT DEFAULT NULL COMMENT '所属租户ID，用于租户级数据隔离',
  ADD KEY idx_tenant_id (tenant_id);

ALTER TABLE ht_order_discount_allocation
  ADD COLUMN tenant_id BIGINT DEFAULT NULL COMMENT '所属租户ID，用于租户级数据隔离',
  ADD KEY idx_tenant_id (tenant_id);

-- Schema: hotel_message
USE hotel_message;

ALTER TABLE ht_message_template
  ADD COLUMN tenant_id BIGINT DEFAULT NULL COMMENT '所属租户ID，用于租户级数据隔离',
  ADD KEY idx_tenant_id (tenant_id);

ALTER TABLE ht_message_send_record
  ADD COLUMN tenant_id BIGINT DEFAULT NULL COMMENT '所属租户ID，用于租户级数据隔离',
  ADD KEY idx_tenant_id (tenant_id);

ALTER TABLE ht_message_subscription
  ADD COLUMN tenant_id BIGINT DEFAULT NULL COMMENT '所属租户ID，用于租户级数据隔离',
  ADD KEY idx_tenant_id (tenant_id);

ALTER TABLE ht_message_consume_record
  ADD COLUMN tenant_id BIGINT DEFAULT NULL COMMENT '所属租户ID，用于租户级数据隔离',
  ADD KEY idx_tenant_id (tenant_id);

ALTER TABLE ht_message_task
  ADD COLUMN tenant_id BIGINT DEFAULT NULL COMMENT '所属租户ID，用于租户级数据隔离',
  ADD KEY idx_tenant_id (tenant_id);

-- Schema: hotel_ops
USE hotel_ops;

ALTER TABLE ht_business_audit_log
  ADD COLUMN tenant_id BIGINT DEFAULT NULL COMMENT '所属租户ID，用于租户级数据隔离',
  ADD KEY idx_tenant_id (tenant_id);

ALTER TABLE ht_business_task
  ADD COLUMN tenant_id BIGINT DEFAULT NULL COMMENT '所属租户ID，用于租户级数据隔离',
  ADD KEY idx_tenant_id (tenant_id);

ALTER TABLE ht_data_export_record
  ADD COLUMN tenant_id BIGINT DEFAULT NULL COMMENT '所属租户ID，用于租户级数据隔离',
  ADD KEY idx_tenant_id (tenant_id);

-- 九个Schema分别扩展本地Outbox

USE hotel_platform;
ALTER TABLE ht_event_outbox
  ADD COLUMN tenant_id BIGINT DEFAULT NULL COMMENT '租户ID',
  ADD COLUMN merchant_id BIGINT DEFAULT NULL COMMENT '商户ID',
  ADD COLUMN store_id BIGINT DEFAULT NULL COMMENT '门店ID',
  ADD COLUMN operator_id BIGINT DEFAULT NULL COMMENT '操作人用户ID',
  ADD COLUMN trace_id VARCHAR(128) DEFAULT NULL COMMENT '分布式链路追踪ID',
  ADD KEY idx_tenant_publish (tenant_id, publish_status, next_retry_time);

USE hotel_merchant;
ALTER TABLE ht_event_outbox
  ADD COLUMN tenant_id BIGINT DEFAULT NULL COMMENT '租户ID',
  ADD COLUMN merchant_id BIGINT DEFAULT NULL COMMENT '商户ID',
  ADD COLUMN store_id BIGINT DEFAULT NULL COMMENT '门店ID',
  ADD COLUMN operator_id BIGINT DEFAULT NULL COMMENT '操作人用户ID',
  ADD COLUMN trace_id VARCHAR(128) DEFAULT NULL COMMENT '分布式链路追踪ID',
  ADD KEY idx_tenant_publish (tenant_id, publish_status, next_retry_time);

USE hotel_product;
ALTER TABLE ht_event_outbox
  ADD COLUMN tenant_id BIGINT DEFAULT NULL COMMENT '租户ID',
  ADD COLUMN merchant_id BIGINT DEFAULT NULL COMMENT '商户ID',
  ADD COLUMN store_id BIGINT DEFAULT NULL COMMENT '门店ID',
  ADD COLUMN operator_id BIGINT DEFAULT NULL COMMENT '操作人用户ID',
  ADD COLUMN trace_id VARCHAR(128) DEFAULT NULL COMMENT '分布式链路追踪ID',
  ADD KEY idx_tenant_publish (tenant_id, publish_status, next_retry_time);

USE hotel_inventory;
ALTER TABLE ht_event_outbox
  ADD COLUMN tenant_id BIGINT DEFAULT NULL COMMENT '租户ID',
  ADD COLUMN merchant_id BIGINT DEFAULT NULL COMMENT '商户ID',
  ADD COLUMN store_id BIGINT DEFAULT NULL COMMENT '门店ID',
  ADD COLUMN operator_id BIGINT DEFAULT NULL COMMENT '操作人用户ID',
  ADD COLUMN trace_id VARCHAR(128) DEFAULT NULL COMMENT '分布式链路追踪ID',
  ADD KEY idx_tenant_publish (tenant_id, publish_status, next_retry_time);

USE hotel_order;
ALTER TABLE ht_event_outbox
  ADD COLUMN tenant_id BIGINT DEFAULT NULL COMMENT '租户ID',
  ADD COLUMN merchant_id BIGINT DEFAULT NULL COMMENT '商户ID',
  ADD COLUMN store_id BIGINT DEFAULT NULL COMMENT '门店ID',
  ADD COLUMN operator_id BIGINT DEFAULT NULL COMMENT '操作人用户ID',
  ADD COLUMN trace_id VARCHAR(128) DEFAULT NULL COMMENT '分布式链路追踪ID',
  ADD KEY idx_tenant_publish (tenant_id, publish_status, next_retry_time);

USE hotel_trade;
ALTER TABLE ht_event_outbox
  ADD COLUMN tenant_id BIGINT DEFAULT NULL COMMENT '租户ID',
  ADD COLUMN merchant_id BIGINT DEFAULT NULL COMMENT '商户ID',
  ADD COLUMN store_id BIGINT DEFAULT NULL COMMENT '门店ID',
  ADD COLUMN operator_id BIGINT DEFAULT NULL COMMENT '操作人用户ID',
  ADD COLUMN trace_id VARCHAR(128) DEFAULT NULL COMMENT '分布式链路追踪ID',
  ADD KEY idx_tenant_publish (tenant_id, publish_status, next_retry_time);

USE hotel_member;
ALTER TABLE ht_event_outbox
  ADD COLUMN tenant_id BIGINT DEFAULT NULL COMMENT '租户ID',
  ADD COLUMN merchant_id BIGINT DEFAULT NULL COMMENT '商户ID',
  ADD COLUMN store_id BIGINT DEFAULT NULL COMMENT '门店ID',
  ADD COLUMN operator_id BIGINT DEFAULT NULL COMMENT '操作人用户ID',
  ADD COLUMN trace_id VARCHAR(128) DEFAULT NULL COMMENT '分布式链路追踪ID',
  ADD KEY idx_tenant_publish (tenant_id, publish_status, next_retry_time);

USE hotel_message;
ALTER TABLE ht_event_outbox
  ADD COLUMN tenant_id BIGINT DEFAULT NULL COMMENT '租户ID',
  ADD COLUMN merchant_id BIGINT DEFAULT NULL COMMENT '商户ID',
  ADD COLUMN store_id BIGINT DEFAULT NULL COMMENT '门店ID',
  ADD COLUMN operator_id BIGINT DEFAULT NULL COMMENT '操作人用户ID',
  ADD COLUMN trace_id VARCHAR(128) DEFAULT NULL COMMENT '分布式链路追踪ID',
  ADD KEY idx_tenant_publish (tenant_id, publish_status, next_retry_time);

USE hotel_ops;
ALTER TABLE ht_event_outbox
  ADD COLUMN tenant_id BIGINT DEFAULT NULL COMMENT '租户ID',
  ADD COLUMN merchant_id BIGINT DEFAULT NULL COMMENT '商户ID',
  ADD COLUMN store_id BIGINT DEFAULT NULL COMMENT '门店ID',
  ADD COLUMN operator_id BIGINT DEFAULT NULL COMMENT '操作人用户ID',
  ADD COLUMN trace_id VARCHAR(128) DEFAULT NULL COMMENT '分布式链路追踪ID',
  ADD KEY idx_tenant_publish (tenant_id, publish_status, next_retry_time);
