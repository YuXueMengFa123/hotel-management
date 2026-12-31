-- 正向：唯一约束作用域允许合法的跨租户/跨商户复用与多个非 owner（owner_guard 为 NULL）。
-- 全部置于事务中，末尾 ROLLBACK，不持久化；最后一行必须为 POSITIVE_UNIQUENESS_PASS。
START TRANSACTION;

INSERT INTO hotel_platform.ht_tenant
(id, tenant_no, tenant_name, tenant_type, tenant_status, init_status, init_request_key, init_request_hash)
VALUES (2903, 'T2903', '正向唯一键验证租户', 'SINGLE', 'PENDING', 'PENDING',
        'POSITIVE_INIT_2903', SHA2('POSITIVE_INIT|2903', 256));

INSERT INTO hotel_platform.ht_tenant_membership
(id, tenant_id, sys_user_id, membership_status, is_owner)
VALUES (1902, 101, 1902, 'ACTIVE', 0), (1903, 101, 1903, 'INVITED', 0);

INSERT INTO hotel_platform.ht_tenant_role
(id, tenant_id, role_code, role_name, data_scope_type, is_system, role_status)
VALUES (2904, 103, 'R_POS', '租户管理员', 'ALL_MERCHANT', 0, 1);

INSERT INTO hotel_merchant.ht_merchant
(id, tenant_id, merchant_no, merchant_name, merchant_status, is_default, request_key)
VALUES (2910, 101, 'M2910', '正向幂等商户A', 'ACTIVE', 0, 'req-pos-key-0001'),
       (2911, 102, 'M2911', '正向幂等商户B', 'ACTIVE', 0, 'req-pos-key-0001');

INSERT INTO hotel_merchant.ht_store
(id, tenant_id, merchant_id, store_no, store_name, request_key)
VALUES (2910, 101, 201, 'S2910', '正向幂等门店A', 'store-pos-key-0001'),
       (2911, 101, 202, 'S2911', '正向幂等门店B', 'store-pos-key-0001');

SELECT 'POSITIVE_UNIQUENESS_PASS' AS positive_result,
       (SELECT COUNT(*) FROM hotel_platform.ht_tenant_membership
        WHERE id IN (1902,1903) AND is_owner = 0 AND owner_guard IS NULL) AS non_owner_memberships,
       (SELECT COUNT(*) FROM hotel_platform.ht_tenant_role
        WHERE id = 2904 AND role_name = '租户管理员') AS cross_tenant_same_role_name,
       (SELECT COUNT(*) FROM hotel_merchant.ht_merchant
        WHERE id IN (2910,2911) AND request_key = 'req-pos-key-0001') AS cross_tenant_same_merchant_key,
       (SELECT COUNT(*) FROM hotel_merchant.ht_store
        WHERE id IN (2910,2911) AND request_key = 'store-pos-key-0001') AS cross_merchant_same_store_key;

ROLLBACK;
