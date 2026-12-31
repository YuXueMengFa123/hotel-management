-- INIT-05 DB V1.4 / 仅结构回滚（P3 -> P1 逆序）
-- 依据：docs/engineering/INIT-05/G1-09-缺口问题单与DB增量变更单.md §2.2 P4 回滚口径
-- 重要：本脚本只撤销 V1.4 新增索引/列并恢复被修改列注释；不会自动还原 P2 规范化前的数据值
--       （tenant_status DISABLED、init_status FAILED/NOT_APPLICABLE、update_time/version 等）。
-- 完整回滚必须优先使用迁移前快照恢复，再核对原数据；本脚本仅用于迁移窗口内结构回退或经批准的纯结构回滚。
SET NAMES utf8mb4;

-- P3 逆序：先删除依赖生成列/组合列的新唯一键。
ALTER TABLE hotel_merchant.ht_store
    DROP INDEX uk_store_merchant_request;

ALTER TABLE hotel_merchant.ht_merchant
    DROP INDEX uk_merchant_tenant_request,
    DROP INDEX uk_merchant_tenant_default;

ALTER TABLE hotel_platform.ht_tenant_role
    DROP INDEX uk_tenant_role_name;

ALTER TABLE hotel_platform.ht_tenant_membership
    DROP INDEX uk_tenant_owner_guard;

ALTER TABLE hotel_platform.ht_tenant
    DROP INDEX uk_tenant_init_request_key;

-- P1 逆序：删除新增列，并恢复 V1.3 原列注释/定义。
ALTER TABLE hotel_merchant.ht_store
    DROP COLUMN version,
    DROP COLUMN request_hash,
    DROP COLUMN request_key,
    DROP COLUMN remark,
    DROP COLUMN contact_phone,
    DROP COLUMN contact_name,
    DROP COLUMN store_type;

ALTER TABLE hotel_merchant.ht_merchant
    DROP COLUMN default_guard,
    DROP COLUMN version,
    DROP COLUMN request_hash,
    DROP COLUMN request_key,
    DROP COLUMN is_default,
    DROP COLUMN address,
    DROP COLUMN city_code;

ALTER TABLE hotel_platform.ht_tenant_role
    DROP COLUMN version,
    DROP COLUMN remark;

ALTER TABLE hotel_platform.ht_tenant_membership
    DROP COLUMN owner_guard,
    DROP COLUMN version,
    DROP COLUMN expire_time,
    DROP COLUMN employee_name,
    DROP COLUMN employee_no,
    MODIFY COLUMN membership_status VARCHAR(20) NOT NULL DEFAULT 'INVITED'
        COMMENT '成员状态：INVITED/ACTIVE/DISABLED/QUIT';

ALTER TABLE hotel_platform.ht_tenant
    DROP COLUMN init_error_message,
    DROP COLUMN init_error_code,
    DROP COLUMN init_last_attempt_time,
    DROP COLUMN init_attempt_count,
    DROP COLUMN init_request_hash,
    DROP COLUMN init_request_key,
    MODIFY COLUMN init_status VARCHAR(20) NOT NULL DEFAULT 'PENDING'
        COMMENT '默认商户初始化状态：PENDING/PROCESSING/SUCCESS/FAILED';

ALTER TABLE hotel_platform.ht_city
    DROP COLUMN version;

ALTER TABLE hotel_platform.ht_platform_config
    DROP COLUMN version;

SELECT 'STRUCTURE_ROLLBACK_DONE' AS rollback_result,
       'P2 数据值仍需由迁移前快照恢复，本脚本不修改数据' AS data_note;
