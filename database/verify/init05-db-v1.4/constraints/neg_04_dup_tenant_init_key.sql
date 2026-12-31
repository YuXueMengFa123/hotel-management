-- 负向：租户初始化 request_key 重复必须被 uk_tenant_init_request_key 拒绝（预期 1062，exit 1）。
INSERT INTO hotel_platform.ht_tenant
(id, tenant_no, tenant_name, tenant_type, tenant_status, init_status, init_request_key, init_request_hash)
VALUES (2903, 'T2903', '重复初始化键租户', 'SINGLE', 'PENDING', 'PENDING',
        'LEGACY_INIT_101', SHA2('LEGACY_INIT|101', 256));
