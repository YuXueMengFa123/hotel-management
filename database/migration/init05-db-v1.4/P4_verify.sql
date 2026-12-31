-- INIT-05 DB V1.4 / P4 迁移后验证（只读）
-- 依据：docs/engineering/INIT-05/G1-09-缺口问题单与DB增量变更单.md §2.2 P4
-- 使用：本脚本只创建会话级临时表并执行 SELECT；最后一行 p4_result 必须为 P4_PASS 才能宣告迁移完成。
-- 注意：P4 是迁移时点验证；后续应用按新契约写入后，不应把“历史非默认商户 key 为 NULL”等时点断言当作运行时约束。
SET NAMES utf8mb4;

DROP TEMPORARY TABLE IF EXISTS tmp_init05_v14_p4_results;
CREATE TEMPORARY TABLE tmp_init05_v14_p4_results (
    check_code VARCHAR(32) NOT NULL,
    check_name VARCHAR(180) NOT NULL,
    violation_count BIGINT NOT NULL,
    sample_ids TEXT NULL,
    required_action VARCHAR(255) NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO tmp_init05_v14_p4_results
SELECT 'P4-01', '残留 tenant_status=DISABLED', COUNT(*),
       COALESCE(GROUP_CONCAT(id ORDER BY id SEPARATOR ','), '-'), '回滚/从快照恢复并修正后重新迁移'
FROM hotel_platform.ht_tenant WHERE tenant_status = 'DISABLED';

INSERT INTO tmp_init05_v14_p4_results
SELECT 'P4-02', 'GROUP 租户必须 NOT_APPLICABLE 且无默认商户', COUNT(*),
       COALESCE(GROUP_CONCAT(id ORDER BY id SEPARATOR ','), '-'), '回滚/从快照恢复并核对 P2-2'
FROM hotel_platform.ht_tenant
WHERE tenant_type = 'GROUP' AND (init_status <> 'NOT_APPLICABLE' OR default_merchant_id IS NOT NULL);

INSERT INTO tmp_init05_v14_p4_results
SELECT 'P4-03', 'SINGLE ACTIVE 必须 SUCCESS + 同租户 ACTIVE 默认商户且 is_default=1', COUNT(*),
       COALESCE(GROUP_CONCAT(t.id ORDER BY t.id SEPARATOR ','), '-'), '回滚/从快照恢复并核对 P2-5'
FROM hotel_platform.ht_tenant t
LEFT JOIN hotel_merchant.ht_merchant m
       ON m.id = t.default_merchant_id AND m.tenant_id = t.id
WHERE t.tenant_type = 'SINGLE' AND t.tenant_status = 'ACTIVE'
  AND NOT (t.init_status = 'SUCCESS' AND t.default_merchant_id IS NOT NULL
           AND m.id IS NOT NULL AND m.merchant_status = 'ACTIVE' AND m.is_default = 1);

INSERT INTO tmp_init05_v14_p4_results
SELECT 'P4-04A', '每租户 is_default=1 数量必须等于 default_merchant_id 是否需要（0/1）', COUNT(*),
       COALESCE(GROUP_CONCAT(x.id ORDER BY x.id SEPARATOR ','), '-'), '回滚/从快照恢复并核对默认商户清单'
FROM (
    SELECT t.id
    FROM hotel_platform.ht_tenant t
    LEFT JOIN hotel_merchant.ht_merchant m ON m.tenant_id = t.id AND m.is_default = 1
    GROUP BY t.id, t.default_merchant_id
    HAVING COUNT(m.id) <> IF(t.default_merchant_id IS NULL, 0, 1)
) x;

INSERT INTO tmp_init05_v14_p4_results
SELECT 'P4-04B', 'default_merchant_id 指向的商户缺失、跨租户或未标记 is_default=1', COUNT(*),
       COALESCE(GROUP_CONCAT(t.id ORDER BY t.id SEPARATOR ','), '-'), '回滚/从快照恢复并核对默认商户清单'
FROM hotel_platform.ht_tenant t
LEFT JOIN hotel_merchant.ht_merchant m
       ON m.id = t.default_merchant_id AND m.tenant_id = t.id
WHERE t.default_merchant_id IS NOT NULL AND (m.id IS NULL OR m.is_default <> 1);

INSERT INTO tmp_init05_v14_p4_results
SELECT 'P4-05', '每租户 owner 数量 != 1', COUNT(*),
       COALESCE(GROUP_CONCAT(x.id ORDER BY x.id SEPARATOR ','), '-'), '回滚/从快照恢复并修复 owner 唯一性'
FROM (
    SELECT t.id
    FROM hotel_platform.ht_tenant t
    LEFT JOIN hotel_platform.ht_tenant_membership m ON m.tenant_id = t.id AND m.is_owner = 1
    GROUP BY t.id
    HAVING COUNT(m.id) <> 1
) x;

INSERT INTO tmp_init05_v14_p4_results
SELECT 'P4-06', '同租户 role_name 重复', COUNT(*),
       COALESCE(GROUP_CONCAT(CONCAT(x.tenant_id, ':', x.role_name) ORDER BY x.tenant_id, x.role_name SEPARATOR ','), '-'),
       '回滚/从快照恢复并修复角色重名'
FROM (
    SELECT tenant_id, role_name
    FROM hotel_platform.ht_tenant_role
    GROUP BY tenant_id, role_name HAVING COUNT(*) > 1
) x;

INSERT INTO tmp_init05_v14_p4_results
SELECT 'P4-07', '默认商户 request_key/request_hash 与固定规则不一致', COUNT(*),
       COALESCE(GROUP_CONCAT(m.id ORDER BY m.id SEPARATOR ','), '-'), '回滚/从快照恢复；检查既有 key/hash 是否被非预期写入'
FROM hotel_merchant.ht_merchant m
JOIN hotel_platform.ht_tenant t
  ON t.default_merchant_id = m.id AND t.id = m.tenant_id
WHERE m.is_default = 1
  AND (m.request_key IS NULL OR m.request_key <> CONCAT('default:', m.tenant_id)
       OR m.request_hash IS NULL
       OR m.request_hash <> SHA2(CONCAT('DEFAULT_MERCHANT|', m.tenant_id), 256));

INSERT INTO tmp_init05_v14_p4_results
SELECT 'P4-08', '迁移时点非默认历史商户不得带创建幂等 key/hash', COUNT(*),
       COALESCE(GROUP_CONCAT(id ORDER BY id SEPARATOR ','), '-'), '核对 P2-5：非默认历史商户 request_key/request_hash 应保持 NULL'
FROM hotel_merchant.ht_merchant
WHERE is_default = 0 AND (request_key IS NOT NULL OR request_hash IS NOT NULL);

INSERT INTO tmp_init05_v14_p4_results
SELECT 'P4-09', '迁移时点历史门店不得带创建幂等 key/hash', COUNT(*),
       COALESCE(GROUP_CONCAT(id ORDER BY id SEPARATOR ','), '-'), '核对 P2：门店 request_key/request_hash 应保持 NULL'
FROM hotel_merchant.ht_store
WHERE request_key IS NOT NULL OR request_hash IS NOT NULL;

INSERT INTO tmp_init05_v14_p4_results
SELECT 'P4-10', 'ht_store.store_type 值域非法', COUNT(*),
       COALESCE(GROUP_CONCAT(id ORDER BY id SEPARATOR ','), '-'), '核对 store_type 默认 STANDARD 或有效历史值'
FROM hotel_merchant.ht_store
WHERE store_type NOT IN ('STANDARD', 'FLAGSHIP', 'BUDGET');

INSERT INTO tmp_init05_v14_p4_results
SELECT 'P4-11', '租户 init_request_key/hash 不一致或非迁移内部 LEGACY_INIT 规则', COUNT(*),
       COALESCE(GROUP_CONCAT(id ORDER BY id SEPARATOR ','), '-'), '核对 P2-3/P2-4 历史幂等回填规则'
FROM hotel_platform.ht_tenant
WHERE (init_request_key IS NULL) <> (init_request_hash IS NULL)
   OR (init_request_key IS NOT NULL
       AND (init_request_key <> CONCAT('LEGACY_INIT_', id)
            OR init_request_hash <> SHA2(CONCAT('LEGACY_INIT|', id), 256)));

INSERT INTO tmp_init05_v14_p4_results
SELECT 'P4-12', 'V1.4 目标列缺失数量（应为 0）', 29 - COUNT(*),
       CONCAT('present=', COUNT(*), '/29'), '核对 P1 是否完整执行；失败则回滚/从快照恢复'
FROM information_schema.columns c
WHERE (c.table_schema, c.table_name, c.column_name) IN (
    ('hotel_platform', 'ht_platform_config', 'version'),
    ('hotel_platform', 'ht_city', 'version'),
    ('hotel_platform', 'ht_tenant', 'init_request_key'),
    ('hotel_platform', 'ht_tenant', 'init_request_hash'),
    ('hotel_platform', 'ht_tenant', 'init_attempt_count'),
    ('hotel_platform', 'ht_tenant', 'init_last_attempt_time'),
    ('hotel_platform', 'ht_tenant', 'init_error_code'),
    ('hotel_platform', 'ht_tenant', 'init_error_message'),
    ('hotel_platform', 'ht_tenant_membership', 'employee_no'),
    ('hotel_platform', 'ht_tenant_membership', 'employee_name'),
    ('hotel_platform', 'ht_tenant_membership', 'expire_time'),
    ('hotel_platform', 'ht_tenant_membership', 'version'),
    ('hotel_platform', 'ht_tenant_membership', 'owner_guard'),
    ('hotel_platform', 'ht_tenant_role', 'remark'),
    ('hotel_platform', 'ht_tenant_role', 'version'),
    ('hotel_merchant', 'ht_merchant', 'city_code'),
    ('hotel_merchant', 'ht_merchant', 'address'),
    ('hotel_merchant', 'ht_merchant', 'is_default'),
    ('hotel_merchant', 'ht_merchant', 'request_key'),
    ('hotel_merchant', 'ht_merchant', 'request_hash'),
    ('hotel_merchant', 'ht_merchant', 'version'),
    ('hotel_merchant', 'ht_merchant', 'default_guard'),
    ('hotel_merchant', 'ht_store', 'store_type'),
    ('hotel_merchant', 'ht_store', 'contact_name'),
    ('hotel_merchant', 'ht_store', 'contact_phone'),
    ('hotel_merchant', 'ht_store', 'remark'),
    ('hotel_merchant', 'ht_store', 'request_key'),
    ('hotel_merchant', 'ht_store', 'request_hash'),
    ('hotel_merchant', 'ht_store', 'version')
);

INSERT INTO tmp_init05_v14_p4_results
SELECT 'P4-13', 'V1.4 新增唯一键缺失数量（应为 0）',
       6 - COUNT(DISTINCT CONCAT(table_schema, '.', table_name, '.', index_name)),
       CONCAT('present=', COUNT(DISTINCT CONCAT(table_schema, '.', table_name, '.', index_name)), '/6'),
       '核对 P3 是否完整执行；失败则回滚/从快照恢复'
FROM information_schema.statistics
WHERE (table_schema, table_name, index_name) IN (
    ('hotel_platform', 'ht_tenant', 'uk_tenant_init_request_key'),
    ('hotel_platform', 'ht_tenant_membership', 'uk_tenant_owner_guard'),
    ('hotel_platform', 'ht_tenant_role', 'uk_tenant_role_name'),
    ('hotel_merchant', 'ht_merchant', 'uk_merchant_tenant_request'),
    ('hotel_merchant', 'ht_merchant', 'uk_merchant_tenant_default'),
    ('hotel_merchant', 'ht_store', 'uk_store_merchant_request')
);

INSERT INTO tmp_init05_v14_p4_results
SELECT 'P4-14', '既有唯一键缺失（应保留 7 个）',
       7 - COUNT(DISTINCT CONCAT(table_schema, '.', table_name, '.', index_name)),
       CONCAT('present=', COUNT(DISTINCT CONCAT(table_schema, '.', table_name, '.', index_name)), '/7'),
       '核对既有 V1.3 唯一键；失败则回滚/从快照恢复'
FROM information_schema.statistics
WHERE NON_UNIQUE = 0
  AND (table_schema, table_name, index_name) IN (
    ('hotel_platform', 'ht_platform_config', 'uk_config_key'),
    ('hotel_platform', 'ht_city', 'uk_city_code'),
    ('hotel_platform', 'ht_tenant', 'uk_tenant_no'),
    ('hotel_platform', 'ht_tenant_role', 'uk_tenant_role_code'),
    ('hotel_merchant', 'ht_merchant', 'uk_merchant_no'),
    ('hotel_merchant', 'ht_store', 'uk_merchant_store_no'),
    ('hotel_merchant', 'ht_store_business_config', 'uk_store_config')
);

-- 迁移后证据快照（不参与违规汇总）。
SELECT 'POST_STATE' AS section;
SELECT t.id, t.tenant_type, t.tenant_status, t.init_status, t.default_merchant_id,
       t.init_request_key, t.init_attempt_count, t.init_error_code, t.init_error_message
FROM hotel_platform.ht_tenant t ORDER BY t.id;
SELECT m.id, m.tenant_id, m.merchant_status, m.is_default, m.request_key, m.request_hash, m.version
FROM hotel_merchant.ht_merchant m ORDER BY m.id;
SELECT id, tenant_id, merchant_id, store_type, contact_name, contact_phone, remark,
       request_key, request_hash, version
FROM hotel_merchant.ht_store ORDER BY id;
SELECT id, tenant_id, sys_user_id, membership_status, is_owner, owner_guard,
       employee_no, employee_name, expire_time, version
FROM hotel_platform.ht_tenant_membership ORDER BY id;
SELECT 'ROW_COUNTS' AS section,
       (SELECT COUNT(*) FROM hotel_platform.ht_platform_config) AS platform_config_rows,
       (SELECT COUNT(*) FROM hotel_platform.ht_city) AS city_rows,
       (SELECT COUNT(*) FROM hotel_platform.ht_tenant) AS tenant_rows,
       (SELECT COUNT(*) FROM hotel_platform.ht_tenant_membership) AS membership_rows,
       (SELECT COUNT(*) FROM hotel_platform.ht_tenant_role) AS role_rows,
       (SELECT COUNT(*) FROM hotel_merchant.ht_merchant) AS merchant_rows,
       (SELECT COUNT(*) FROM hotel_merchant.ht_store) AS store_rows;

SELECT check_code, check_name, violation_count, sample_ids, required_action
FROM tmp_init05_v14_p4_results ORDER BY check_code;

SELECT COALESCE(SUM(violation_count), 0) INTO @p4_violation_total
FROM tmp_init05_v14_p4_results;

SELECT @p4_violation_total AS violation_total,
       IF(@p4_violation_total = 0, 'P4_PASS', 'P4_BLOCKED') AS p4_result;
