-- INIT-05 DB V1.4 / 迁移后数据与结构断言（只读，会话临时表）
-- 依赖：baseline + 01_valid_legacy_fixture.sql + P0~P4。最后一行 checks_result 必须为 CHECKS_PASS。
SET NAMES utf8mb4;

DROP TEMPORARY TABLE IF EXISTS tmp_init05_v14_checks;
CREATE TEMPORARY TABLE tmp_init05_v14_checks (
    test_code VARCHAR(32) NOT NULL,
    expected VARCHAR(120) NOT NULL,
    actual VARCHAR(120) NOT NULL,
    passed TINYINT NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO tmp_init05_v14_checks
SELECT 'CHK-01', '1', CAST(x.c AS CHAR), IF(x.c = 1, 1, 0) FROM (
  SELECT COUNT(*) c FROM hotel_platform.ht_tenant
  WHERE id = 100 AND tenant_type = 'GROUP' AND tenant_status = 'ACTIVE'
    AND init_status = 'NOT_APPLICABLE' AND default_merchant_id IS NULL
) x;

INSERT INTO tmp_init05_v14_checks
SELECT 'CHK-02', '1', CAST(x.c AS CHAR), IF(x.c = 1, 1, 0) FROM (
  SELECT COUNT(*) c FROM hotel_platform.ht_tenant
  WHERE id = 104 AND tenant_status = 'SUSPENDED' AND init_status = 'SUCCESS'
    AND version = 3 AND default_merchant_id = 205
    AND update_time > TIMESTAMP('2026-01-02 00:00:00')
) x;

INSERT INTO tmp_init05_v14_checks
SELECT 'CHK-03', '2', CAST(x.c AS CHAR), IF(x.c = 2, 1, 0) FROM (
  SELECT COUNT(*) c FROM hotel_platform.ht_tenant
  WHERE (id = 105 AND tenant_status = 'SUSPENDED' AND init_status = 'SUCCESS' AND version = 0)
     OR (id = 106 AND tenant_status = 'CLOSED' AND init_status = 'SUCCESS' AND version = 0)
) x;

INSERT INTO tmp_init05_v14_checks
SELECT 'CHK-04', '1', CAST(x.c AS CHAR), IF(x.c = 1, 1, 0) FROM (
  SELECT COUNT(*) c FROM hotel_platform.ht_tenant
  WHERE id = 101 AND tenant_status = 'ACTIVE' AND init_status = 'SUCCESS'
    AND default_merchant_id = 201 AND version = 3
) x;

INSERT INTO tmp_init05_v14_checks
SELECT 'CHK-05', '4', CAST(x.c AS CHAR), IF(x.c = 4, 1, 0) FROM (
  SELECT COUNT(*) c FROM hotel_platform.ht_tenant
  WHERE id IN (101,104,105,106)
    AND init_request_key = CONCAT('LEGACY_INIT_', id)
    AND init_request_hash = SHA2(CONCAT('LEGACY_INIT|', id), 256)
    AND init_attempt_count = 0 AND init_last_attempt_time IS NULL
) x;

INSERT INTO tmp_init05_v14_checks
SELECT 'CHK-06', '2', CAST(x.c AS CHAR), IF(x.c = 2, 1, 0) FROM (
  SELECT COUNT(*) c FROM hotel_platform.ht_tenant
  WHERE id IN (102,103)
    AND tenant_status = 'PENDING' AND init_status = 'FAILED'
    AND init_error_code = 'LEGACY_NOT_INITIALIZED'
    AND init_error_message = '历史租户未完成默认商户初始化，请联系平台管理员重试'
    AND init_attempt_count = 0 AND init_last_attempt_time IS NULL
    AND init_request_key = CONCAT('LEGACY_INIT_', id)
    AND init_request_hash = SHA2(CONCAT('LEGACY_INIT|', id), 256)
    AND default_merchant_id IS NULL
) x;

INSERT INTO tmp_init05_v14_checks
SELECT 'CHK-07', '1', CAST(x.c AS CHAR), IF(x.c = 1, 1, 0) FROM (
  SELECT COUNT(*) c FROM hotel_platform.ht_tenant
  WHERE id = 100 AND init_request_key IS NULL AND init_request_hash IS NULL
    AND init_attempt_count = 0 AND init_last_attempt_time IS NULL
    AND init_error_code IS NULL AND init_error_message IS NULL
) x;

INSERT INTO tmp_init05_v14_checks
SELECT 'CHK-08', '4', CAST(x.c AS CHAR), IF(x.c = 4, 1, 0) FROM (
  SELECT COUNT(*) c FROM hotel_merchant.ht_merchant
  WHERE id IN (201,205,206,207) AND is_default = 1 AND version = 0
    AND request_key = CONCAT('default:', tenant_id)
    AND request_hash = SHA2(CONCAT('DEFAULT_MERCHANT|', tenant_id), 256)
) x;

INSERT INTO tmp_init05_v14_checks
SELECT 'CHK-09', '3', CAST(x.c AS CHAR), IF(x.c = 3, 1, 0) FROM (
  SELECT COUNT(*) c FROM hotel_merchant.ht_merchant
  WHERE id IN (202,203,210) AND is_default = 0 AND version = 0
    AND request_key IS NULL AND request_hash IS NULL
) x;

INSERT INTO tmp_init05_v14_checks
SELECT 'CHK-10', '7', CAST(x.c AS CHAR), IF(x.c = 7, 1, 0) FROM (
  SELECT COUNT(*) c FROM hotel_merchant.ht_merchant
) x;

INSERT INTO tmp_init05_v14_checks
SELECT 'CHK-11', '4', CAST(x.c AS CHAR), IF(x.c = 4, 1, 0) FROM (
  SELECT COUNT(*) c FROM hotel_merchant.ht_store
  WHERE store_type = 'STANDARD' AND version = 0
    AND request_key IS NULL AND request_hash IS NULL
    AND contact_name IS NULL AND contact_phone IS NULL AND remark IS NULL
) x;

INSERT INTO tmp_init05_v14_checks
SELECT 'CHK-12', '1', CAST(x.c AS CHAR), IF(x.c = 1, 1, 0) FROM (
  SELECT COUNT(*) c FROM hotel_merchant.ht_store_business_config
  WHERE id = 701 AND version = 4 AND confirm_mode = 'MANUAL'
    AND confirm_timeout_minutes = 30 AND oversell_limit = 0
) x;

INSERT INTO tmp_init05_v14_checks
SELECT 'CHK-13', '9', CAST(x.c AS CHAR), IF(x.c = 9, 1, 0) FROM (
  SELECT COUNT(*) c FROM hotel_platform.ht_tenant_membership
  WHERE version = 0
    AND ((is_owner = 1 AND owner_guard = tenant_id) OR (is_owner = 0 AND owner_guard IS NULL))
    AND employee_no IS NULL AND employee_name IS NULL AND expire_time IS NULL
) x;

INSERT INTO tmp_init05_v14_checks
SELECT 'CHK-14', '1', CAST(x.c AS CHAR), IF(x.c = 1, 1, 0) FROM (
  SELECT COUNT(*) c FROM hotel_platform.ht_tenant_membership
  WHERE id = 1009 AND membership_status = 'INVITED'
    AND (SELECT COUNT(*) FROM hotel_platform.ht_tenant_membership WHERE membership_status = 'INVITED') = 1
) x;

INSERT INTO tmp_init05_v14_checks
SELECT 'CHK-15', '2', CAST(x.c AS CHAR), IF(x.c = 2, 1, 0) FROM (
  SELECT COUNT(*) c FROM hotel_platform.ht_tenant_role
  WHERE role_name = '租户管理员' AND tenant_id IN (101,102)
    AND version = 0 AND remark IS NULL
) x;

INSERT INTO tmp_init05_v14_checks
SELECT 'CHK-16', '1', CAST(x.c AS CHAR), IF(x.c = 1, 1, 0) FROM (
  SELECT COUNT(*) c FROM hotel_platform.ht_tenant_role_permission WHERE id = 401
    AND tenant_id = 101 AND role_id = 301 AND permission_code = 'tenant:view'
) x;

INSERT INTO tmp_init05_v14_checks
SELECT 'CHK-17', '2', CAST(x.c AS CHAR), IF(x.c = 2, 1, 0) FROM (
  SELECT COUNT(*) c FROM hotel_platform.ht_tenant_membership_role WHERE id IN (501,502)
) x;

INSERT INTO tmp_init05_v14_checks
SELECT 'CHK-18', '1', CAST(x.c AS CHAR), IF(x.c = 1, 1, 0) FROM (
  SELECT COUNT(*) c FROM hotel_platform.ht_platform_config WHERE id = 1
    AND config_key = 'hotel.name' AND config_value = 'INIT05 验证酒店' AND version = 0
) x;

INSERT INTO tmp_init05_v14_checks
SELECT 'CHK-19', '1', CAST(x.c AS CHAR), IF(x.c = 1, 1, 0) FROM (
  SELECT COUNT(*) c FROM hotel_platform.ht_city
  WHERE id = 1 AND city_code = '110100' AND version = 0
) x;

INSERT INTO tmp_init05_v14_checks
SELECT 'CHK-20', '2', CAST(x.c AS CHAR), IF(x.c = 2, 1, 0) FROM (
  SELECT COUNT(*) c FROM (
    SELECT id FROM hotel_platform.ht_event_outbox
    WHERE id = 601 AND tenant_id = 101 AND publish_status = 'PENDING' AND retry_count = 0
      AND JSON_UNQUOTE(JSON_EXTRACT(payload, '$.tenantId')) = '101'
    UNION ALL
    SELECT id FROM hotel_merchant.ht_event_outbox
    WHERE id = 1001 AND tenant_id = 101 AND aggregate_id = '201'
      AND publish_status = 'PENDING' AND retry_count = 0
      AND JSON_UNQUOTE(JSON_EXTRACT(payload, '$.merchantId')) = '201'
  ) e
) x;

INSERT INTO tmp_init05_v14_checks
SELECT 'CHK-21', '2', CAST(x.c AS CHAR), IF(x.c = 2, 1, 0) FROM (
  SELECT COUNT(*) c FROM (
    SELECT id FROM hotel_merchant.ht_merchant_user WHERE id = 801 AND sys_user_id = 1199
    UNION ALL
    SELECT id FROM hotel_merchant.ht_store_user WHERE id = 901 AND store_id = 301 AND sys_user_id = 1199
  ) u
) x;

INSERT INTO tmp_init05_v14_checks
SELECT 'CHK-22', '2', CAST(x.c AS CHAR), IF(x.c = 2, 1, 0) FROM (
  SELECT COUNT(*) c FROM information_schema.columns
  WHERE table_schema IN ('hotel_platform','hotel_merchant')
    AND ((table_name = 'ht_tenant_membership' AND column_name = 'owner_guard')
      OR (table_name = 'ht_merchant' AND column_name = 'default_guard'))
    AND extra LIKE '%STORED GENERATED%'
) x;

INSERT INTO tmp_init05_v14_checks
SELECT 'CHK-23', '2', CAST(x.c AS CHAR), IF(x.c = 2, 1, 0) FROM (
  SELECT COUNT(*) c FROM information_schema.columns
  WHERE (table_schema = 'hotel_platform' AND table_name = 'ht_tenant'
         AND column_name = 'init_status' AND column_comment LIKE '%NOT_APPLICABLE%')
     OR (table_schema = 'hotel_platform' AND table_name = 'ht_tenant_membership'
         AND column_name = 'membership_status' AND column_comment LIKE '%CLOSED%')
) x;

INSERT INTO tmp_init05_v14_checks
SELECT 'CHK-24', '7', CAST(x.c AS CHAR), IF(x.c = 7, 1, 0) FROM (
  SELECT COUNT(*) c FROM hotel_platform.ht_tenant
) x;

INSERT INTO tmp_init05_v14_checks
SELECT 'CHK-25', '0', CAST(x.c AS CHAR), IF(x.c = 0, 1, 0) FROM (
  SELECT COUNT(*) c FROM hotel_platform.ht_tenant t
  LEFT JOIN hotel_merchant.ht_merchant m
         ON m.id = t.default_merchant_id AND m.tenant_id = t.id
  WHERE t.default_merchant_id IS NOT NULL AND m.id IS NULL
) x;

SELECT test_code, expected, actual, passed
FROM tmp_init05_v14_checks ORDER BY test_code;

SELECT COUNT(*) AS total_checks,
       COALESCE(SUM(passed), 0) AS passed_checks,
       COALESCE(SUM(passed <> 1), 0) AS failed_checks
FROM tmp_init05_v14_checks;

SELECT IF(COALESCE(SUM(passed <> 1), 0) = 0, 'CHECKS_PASS', 'CHECKS_FAILED') AS checks_result
FROM tmp_init05_v14_checks;
