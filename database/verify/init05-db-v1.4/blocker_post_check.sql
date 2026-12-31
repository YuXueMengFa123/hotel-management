-- P0_BLOCKED 后校验：不得执行任何 DDL，V1.4 新列/新唯一键数量必须为 0。
SET NAMES utf8mb4;

SELECT
    (SELECT COUNT(*) FROM information_schema.columns c
     WHERE (c.table_schema, c.table_name, c.column_name) IN (
       ('hotel_platform','ht_platform_config','version'),
       ('hotel_platform','ht_city','version'),
       ('hotel_platform','ht_tenant','init_request_key'),
       ('hotel_platform','ht_tenant','init_request_hash'),
       ('hotel_platform','ht_tenant','init_attempt_count'),
       ('hotel_platform','ht_tenant','init_last_attempt_time'),
       ('hotel_platform','ht_tenant','init_error_code'),
       ('hotel_platform','ht_tenant','init_error_message'),
       ('hotel_platform','ht_tenant_membership','employee_no'),
       ('hotel_platform','ht_tenant_membership','employee_name'),
       ('hotel_platform','ht_tenant_membership','expire_time'),
       ('hotel_platform','ht_tenant_membership','version'),
       ('hotel_platform','ht_tenant_membership','owner_guard'),
       ('hotel_platform','ht_tenant_role','remark'),
       ('hotel_platform','ht_tenant_role','version'),
       ('hotel_merchant','ht_merchant','city_code'),
       ('hotel_merchant','ht_merchant','address'),
       ('hotel_merchant','ht_merchant','is_default'),
       ('hotel_merchant','ht_merchant','request_key'),
       ('hotel_merchant','ht_merchant','request_hash'),
       ('hotel_merchant','ht_merchant','version'),
       ('hotel_merchant','ht_merchant','default_guard'),
       ('hotel_merchant','ht_store','store_type'),
       ('hotel_merchant','ht_store','contact_name'),
       ('hotel_merchant','ht_store','contact_phone'),
       ('hotel_merchant','ht_store','remark'),
       ('hotel_merchant','ht_store','request_key'),
       ('hotel_merchant','ht_store','request_hash'),
       ('hotel_merchant','ht_store','version')
     )) AS v14_columns_present,
    (SELECT COUNT(DISTINCT CONCAT(table_schema,'.',table_name,'.',index_name))
     FROM information_schema.statistics
     WHERE (table_schema, table_name, index_name) IN (
       ('hotel_platform','ht_tenant','uk_tenant_init_request_key'),
       ('hotel_platform','ht_tenant_membership','uk_tenant_owner_guard'),
       ('hotel_platform','ht_tenant_role','uk_tenant_role_name'),
       ('hotel_merchant','ht_merchant','uk_merchant_tenant_request'),
       ('hotel_merchant','ht_merchant','uk_merchant_tenant_default'),
       ('hotel_merchant','ht_store','uk_store_merchant_request')
     )) AS v14_indexes_present,
    (SELECT COUNT(*) FROM hotel_platform.ht_tenant) AS tenant_rows;

SELECT IF(
    (SELECT COUNT(*) FROM information_schema.columns c
     WHERE (c.table_schema, c.table_name, c.column_name) IN (
       ('hotel_platform','ht_platform_config','version'),
       ('hotel_platform','ht_city','version'),
       ('hotel_platform','ht_tenant','init_request_key'),
       ('hotel_platform','ht_tenant','init_request_hash'),
       ('hotel_platform','ht_tenant','init_attempt_count'),
       ('hotel_platform','ht_tenant','init_last_attempt_time'),
       ('hotel_platform','ht_tenant','init_error_code'),
       ('hotel_platform','ht_tenant','init_error_message'),
       ('hotel_platform','ht_tenant_membership','employee_no'),
       ('hotel_platform','ht_tenant_membership','employee_name'),
       ('hotel_platform','ht_tenant_membership','expire_time'),
       ('hotel_platform','ht_tenant_membership','version'),
       ('hotel_platform','ht_tenant_membership','owner_guard'),
       ('hotel_platform','ht_tenant_role','remark'),
       ('hotel_platform','ht_tenant_role','version'),
       ('hotel_merchant','ht_merchant','city_code'),
       ('hotel_merchant','ht_merchant','address'),
       ('hotel_merchant','ht_merchant','is_default'),
       ('hotel_merchant','ht_merchant','request_key'),
       ('hotel_merchant','ht_merchant','request_hash'),
       ('hotel_merchant','ht_merchant','version'),
       ('hotel_merchant','ht_merchant','default_guard'),
       ('hotel_merchant','ht_store','store_type'),
       ('hotel_merchant','ht_store','contact_name'),
       ('hotel_merchant','ht_store','contact_phone'),
       ('hotel_merchant','ht_store','remark'),
       ('hotel_merchant','ht_store','request_key'),
       ('hotel_merchant','ht_store','request_hash'),
       ('hotel_merchant','ht_store','version')
     )) = 0
    AND (SELECT COUNT(DISTINCT CONCAT(table_schema,'.',table_name,'.',index_name))
         FROM information_schema.statistics
         WHERE (table_schema, table_name, index_name) IN (
           ('hotel_platform','ht_tenant','uk_tenant_init_request_key'),
           ('hotel_platform','ht_tenant_membership','uk_tenant_owner_guard'),
           ('hotel_platform','ht_tenant_role','uk_tenant_role_name'),
           ('hotel_merchant','ht_merchant','uk_merchant_tenant_request'),
           ('hotel_merchant','ht_merchant','uk_merchant_tenant_default'),
           ('hotel_merchant','ht_store','uk_store_merchant_request')
         )) = 0,
    'BLOCKER_SCHEMA_UNCHANGED_PASS', 'BLOCKER_SCHEMA_CHANGED') AS blocker_post_result;
