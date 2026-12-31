-- 快照恢复后校验：应回到 V1.3 结构与夹具原值。
-- 预期最后一行 restore_result = RESTORE_CHECK_PASS。
SET NAMES utf8mb4;

SELECT
    (SELECT COUNT(*) FROM information_schema.columns c
     WHERE c.table_schema IN ('hotel_platform','hotel_merchant')
       AND c.column_name IN ('init_request_key','owner_guard','default_guard','is_default','store_type')) AS v14_marker_columns,
    (SELECT tenant_status FROM hotel_platform.ht_tenant WHERE id = 104) AS tenant104_status,
    (SELECT version FROM hotel_platform.ht_tenant WHERE id = 104) AS tenant104_version,
    (SELECT init_status FROM hotel_platform.ht_tenant WHERE id = 100) AS tenant100_init_status,
    (SELECT init_status FROM hotel_platform.ht_tenant WHERE id = 102) AS tenant102_init_status,
    (SELECT COUNT(*) FROM hotel_platform.ht_tenant) AS tenant_rows,
    (SELECT COUNT(*) FROM hotel_platform.ht_tenant_membership) AS membership_rows,
    (SELECT COUNT(*) FROM hotel_platform.ht_tenant_role) AS role_rows,
    (SELECT COUNT(*) FROM hotel_merchant.ht_merchant) AS merchant_rows,
    (SELECT COUNT(*) FROM hotel_merchant.ht_store) AS store_rows;

SELECT IF(
    (SELECT COUNT(*) FROM information_schema.columns c
     WHERE c.table_schema IN ('hotel_platform','hotel_merchant')
       AND c.column_name IN ('init_request_key','owner_guard','default_guard','is_default','store_type')) = 0
    AND (SELECT COUNT(*) FROM hotel_platform.ht_tenant
         WHERE id = 104 AND tenant_status = 'DISABLED' AND version = 2) = 1
    AND (SELECT COUNT(*) FROM hotel_platform.ht_tenant
         WHERE id = 100 AND init_status = 'SUCCESS' AND init_status <> 'NOT_APPLICABLE') = 1
    AND (SELECT COUNT(*) FROM hotel_platform.ht_tenant
         WHERE id = 102 AND init_status = 'PENDING') = 1
    AND (SELECT COUNT(*) FROM hotel_platform.ht_tenant
         WHERE id = 103 AND init_status = 'PROCESSING') = 1
    AND (SELECT COUNT(*) FROM hotel_platform.ht_tenant) = 7
    AND (SELECT COUNT(*) FROM hotel_platform.ht_tenant_membership) = 9
    AND (SELECT COUNT(*) FROM hotel_platform.ht_tenant_role) = 4
    AND (SELECT COUNT(*) FROM hotel_merchant.ht_merchant) = 7
    AND (SELECT COUNT(*) FROM hotel_merchant.ht_store) = 4,
    'RESTORE_CHECK_PASS', 'RESTORE_CHECK_FAILED') AS restore_result;
