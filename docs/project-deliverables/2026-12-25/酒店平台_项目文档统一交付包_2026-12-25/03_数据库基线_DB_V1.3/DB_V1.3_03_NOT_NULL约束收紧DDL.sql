-- DB V1.3 Phase 3: NOT NULL约束收紧
-- 仅在Phase 2数据回填完成且下列NULL检查全部为0后执行。
-- 若任一检查不为0，停止执行并修复数据。


USE hotel_merchant;

ALTER TABLE ht_merchant MODIFY COLUMN tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户级数据隔离';
ALTER TABLE ht_store MODIFY COLUMN tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户级数据隔离';
ALTER TABLE ht_store_business_config MODIFY COLUMN tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户级数据隔离';
ALTER TABLE ht_merchant_user MODIFY COLUMN tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户级数据隔离';
ALTER TABLE ht_store_user MODIFY COLUMN tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户级数据隔离';

USE hotel_product;

ALTER TABLE ht_room_type MODIFY COLUMN tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户级数据隔离';
ALTER TABLE ht_physical_room MODIFY COLUMN tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户级数据隔离';
ALTER TABLE ht_room_type_facility MODIFY COLUMN tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户级数据隔离';
ALTER TABLE ht_room_image MODIFY COLUMN tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户级数据隔离';
ALTER TABLE ht_room_price_rule MODIFY COLUMN tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户级数据隔离';
ALTER TABLE ht_hourly_package MODIFY COLUMN tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户级数据隔离';
ALTER TABLE ht_hourly_price_rule MODIFY COLUMN tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户级数据隔离';
ALTER TABLE ht_long_rent_plan MODIFY COLUMN tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户级数据隔离';
ALTER TABLE ht_room_type_sale_config MODIFY COLUMN tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户级数据隔离';

USE hotel_inventory;

ALTER TABLE ht_room_type_day_inventory MODIFY COLUMN tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户级数据隔离';
ALTER TABLE ht_room_type_time_inventory MODIFY COLUMN tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户级数据隔离';
ALTER TABLE ht_inventory_lock MODIFY COLUMN tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户级数据隔离';
ALTER TABLE ht_inventory_lock_item MODIFY COLUMN tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户级数据隔离';
ALTER TABLE ht_inventory_change_log MODIFY COLUMN tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户级数据隔离';
ALTER TABLE ht_room_resource_lock MODIFY COLUMN tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户级数据隔离';
ALTER TABLE ht_room_occupancy MODIFY COLUMN tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户级数据隔离';
ALTER TABLE ht_inventory_reconcile_record MODIFY COLUMN tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户级数据隔离';

USE hotel_order;

ALTER TABLE ht_order MODIFY COLUMN tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户级数据隔离';
ALTER TABLE ht_order_item MODIFY COLUMN tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户级数据隔离';
ALTER TABLE ht_order_room MODIFY COLUMN tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户级数据隔离';
ALTER TABLE ht_guest MODIFY COLUMN tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户级数据隔离';
ALTER TABLE ht_order_room_guest MODIFY COLUMN tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户级数据隔离';
ALTER TABLE ht_order_status_log MODIFY COLUMN tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户级数据隔离';
ALTER TABLE ht_order_cancel MODIFY COLUMN tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户级数据隔离';
ALTER TABLE ht_order_checkin MODIFY COLUMN tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户级数据隔离';
ALTER TABLE ht_order_checkout MODIFY COLUMN tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户级数据隔离';
ALTER TABLE ht_order_room_change MODIFY COLUMN tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户级数据隔离';
ALTER TABLE ht_long_rent_order MODIFY COLUMN tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户级数据隔离';
ALTER TABLE ht_long_rent_bill MODIFY COLUMN tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户级数据隔离';
ALTER TABLE ht_long_rent_bill_detail MODIFY COLUMN tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户级数据隔离';
ALTER TABLE ht_long_rent_renewal MODIFY COLUMN tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户级数据隔离';
ALTER TABLE ht_long_rent_termination MODIFY COLUMN tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户级数据隔离';

USE hotel_trade;

ALTER TABLE ht_payment_order MODIFY COLUMN tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户级数据隔离';
ALTER TABLE ht_payment_transaction MODIFY COLUMN tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户级数据隔离';
ALTER TABLE ht_refund_order MODIFY COLUMN tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户级数据隔离';
ALTER TABLE ht_merchant_account MODIFY COLUMN tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户级数据隔离';
ALTER TABLE ht_account_ledger MODIFY COLUMN tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户级数据隔离';
ALTER TABLE ht_commission_rule MODIFY COLUMN tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户级数据隔离';
ALTER TABLE ht_commission_detail MODIFY COLUMN tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户级数据隔离';
ALTER TABLE ht_settlement_order MODIFY COLUMN tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户级数据隔离';
ALTER TABLE ht_settlement_detail MODIFY COLUMN tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户级数据隔离';
ALTER TABLE ht_withdrawal_order MODIFY COLUMN tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户级数据隔离';
ALTER TABLE ht_trade_reconcile_record MODIFY COLUMN tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户级数据隔离';

USE hotel_member;

ALTER TABLE ht_member MODIFY COLUMN tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户级数据隔离';
ALTER TABLE ht_member_level MODIFY COLUMN tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户级数据隔离';
ALTER TABLE ht_member_level_rule MODIFY COLUMN tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户级数据隔离';
ALTER TABLE ht_coupon_template MODIFY COLUMN tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户级数据隔离';
ALTER TABLE ht_member_coupon MODIFY COLUMN tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户级数据隔离';
ALTER TABLE ht_coupon_receive_record MODIFY COLUMN tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户级数据隔离';
ALTER TABLE ht_coupon_use_record MODIFY COLUMN tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户级数据隔离';
ALTER TABLE ht_order_discount_allocation MODIFY COLUMN tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户级数据隔离';

USE hotel_message;

ALTER TABLE ht_message_send_record MODIFY COLUMN tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户级数据隔离';
ALTER TABLE ht_message_subscription MODIFY COLUMN tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户级数据隔离';