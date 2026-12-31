-- P2 保护触发后校验：P2 在任何 UPDATE 前已阻断，业务数据应保持 P1 后的原值。
-- 预期最后一行 p2_guard_result = P2_GUARD_UNCHANGED_PASS。
SET NAMES utf8mb4;

SELECT
    (SELECT tenant_status FROM hotel_platform.ht_tenant WHERE id = 104) AS tenant104_status,
    (SELECT version FROM hotel_platform.ht_tenant WHERE id = 104) AS tenant104_version,
    (SELECT init_status FROM hotel_platform.ht_tenant WHERE id = 100) AS tenant100_init_status,
    (SELECT init_status FROM hotel_platform.ht_tenant WHERE id = 102) AS tenant102_init_status,
    (SELECT COALESCE(init_request_key, '<NULL>') FROM hotel_platform.ht_tenant WHERE id = 102) AS tenant102_init_key,
    (SELECT is_default FROM hotel_merchant.ht_merchant WHERE id = 201) AS merchant201_is_default,
    (SELECT request_key FROM hotel_merchant.ht_merchant WHERE id = 201) AS merchant201_request_key,
    (SELECT is_default FROM hotel_merchant.ht_merchant WHERE id = 205) AS merchant205_is_default,
    (SELECT request_hash FROM hotel_merchant.ht_merchant WHERE id = 205) AS merchant205_request_hash;

SELECT IF(
    (SELECT COUNT(*) FROM hotel_platform.ht_tenant
     WHERE id = 104 AND tenant_status = 'DISABLED' AND version = 2) = 1
    AND (SELECT COUNT(*) FROM hotel_platform.ht_tenant
         WHERE id = 100 AND init_status = 'SUCCESS') = 1
    AND (SELECT COUNT(*) FROM hotel_platform.ht_tenant
         WHERE id = 102 AND init_status = 'PENDING' AND init_request_key IS NULL
           AND init_error_code IS NULL) = 1
    AND (SELECT COUNT(*) FROM hotel_platform.ht_tenant
         WHERE id = 103 AND init_status = 'PROCESSING' AND init_request_key IS NULL) = 1
    AND (SELECT COUNT(*) FROM hotel_merchant.ht_merchant
         WHERE id = 201 AND is_default = 0 AND request_key = 'wrong-key-0001') = 1
    AND (SELECT COUNT(*) FROM hotel_merchant.ht_merchant
         WHERE id = 205 AND is_default = 0
           AND request_hash = SHA2('WRONG_HASH_FOR_GUARD_TEST', 256)) = 1
    AND (SELECT COUNT(*) FROM hotel_merchant.ht_merchant
         WHERE id = 202 AND is_default = 0 AND request_key IS NULL) = 1,
    'P2_GUARD_UNCHANGED_PASS', 'P2_GUARD_UNCHANGED_FAILED') AS p2_guard_result;
