-- INIT-05 DB V1.4 / P0 只读前置检查
-- 依据：docs/engineering/INIT-05/G1-09-缺口问题单与DB增量变更单.md §2.2 P0
-- 规则：本脚本仅创建会话级临时表与执行 SELECT，不修改持久化数据。
-- 使用：结果集的最后一行 p0_result 必须为 P0_PASS 才能执行 P1；P0_BLOCKED 必须停止迁移并人工处置。
SET NAMES utf8mb4;
SET SESSION group_concat_max_len = 65535;

DROP TEMPORARY TABLE IF EXISTS tmp_init05_v14_p0_results;
CREATE TEMPORARY TABLE tmp_init05_v14_p0_results (
    check_code VARCHAR(32) NOT NULL,
    check_name VARCHAR(160) NOT NULL,
    blocker_count BIGINT NOT NULL,
    blocker_ids TEXT NULL,
    required_action VARCHAR(255) NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- P0-01 目标数据库版本：DB V1.4 依赖 MySQL 8.0 的生成列、DATETIME(3) 与唯一索引能力。
INSERT INTO tmp_init05_v14_p0_results
SELECT 'P0-01', 'MySQL 主版本 >= 8', IF(CAST(SUBSTRING_INDEX(VERSION(), '.', 1) AS UNSIGNED) < 8, 1, 0),
       VERSION(), '升级到 MySQL 8.0 并重新评审后再迁移';

-- P0-02 枚举合法性（旧值 DISABLED 允许存在并将在 P2 映射为 SUSPENDED）。
INSERT INTO tmp_init05_v14_p0_results
SELECT 'P0-02A', 'ht_tenant.tenant_type 未知值', COUNT(*),
       COALESCE(GROUP_CONCAT(id ORDER BY id SEPARATOR ','), '-'), '人工修正租户类型后再迁移'
FROM hotel_platform.ht_tenant WHERE tenant_type NOT IN ('GROUP', 'SINGLE');

INSERT INTO tmp_init05_v14_p0_results
SELECT 'P0-02B', 'ht_tenant.tenant_status 未知值', COUNT(*),
       COALESCE(GROUP_CONCAT(id ORDER BY id SEPARATOR ','), '-'), '人工修正租户状态后再迁移'
FROM hotel_platform.ht_tenant
WHERE tenant_status NOT IN ('PENDING', 'ACTIVE', 'SUSPENDED', 'CLOSED', 'DISABLED');

INSERT INTO tmp_init05_v14_p0_results
SELECT 'P0-02C', 'ht_tenant.init_status 未知值', COUNT(*),
       COALESCE(GROUP_CONCAT(id ORDER BY id SEPARATOR ','), '-'), '人工修正初始化状态后再迁移'
FROM hotel_platform.ht_tenant WHERE init_status NOT IN ('PENDING', 'PROCESSING', 'SUCCESS', 'FAILED');

INSERT INTO tmp_init05_v14_p0_results
SELECT 'P0-02D', 'ht_tenant_membership.membership_status 未知值', COUNT(*),
       COALESCE(GROUP_CONCAT(id ORDER BY id SEPARATOR ','), '-'), '人工修正成员状态后再迁移'
FROM hotel_platform.ht_tenant_membership
WHERE membership_status NOT IN ('INVITED', 'ACTIVE', 'DISABLED', 'QUIT', 'CLOSED');

INSERT INTO tmp_init05_v14_p0_results
SELECT 'P0-02E', 'ht_tenant_role.data_scope_type 未知值', COUNT(*),
       COALESCE(GROUP_CONCAT(id ORDER BY id SEPARATOR ','), '-'), '人工修正角色数据范围后再迁移'
FROM hotel_platform.ht_tenant_role
WHERE data_scope_type NOT IN ('ALL_MERCHANT', 'ASSIGNED_MERCHANT', 'ASSIGNED_STORE');

-- P0-03 默认商户引用必须存在且同租户。
INSERT INTO tmp_init05_v14_p0_results
SELECT 'P0-03', '默认商户引用缺失、悬空或跨租户', COUNT(*),
       COALESCE(GROUP_CONCAT(t.id ORDER BY t.id SEPARATOR ','), '-'), '人工修复 default_merchant_id 或商户归属后再迁移'
FROM hotel_platform.ht_tenant t
LEFT JOIN hotel_merchant.ht_merchant m ON m.id = t.default_merchant_id
WHERE t.default_merchant_id IS NOT NULL
  AND (m.id IS NULL OR m.tenant_id <> t.id);

-- P0-04 GROUP 租户不得带默认商户。
INSERT INTO tmp_init05_v14_p0_results
SELECT 'P0-04', 'GROUP 租户存在 default_merchant_id', COUNT(*),
       COALESCE(GROUP_CONCAT(id ORDER BY id SEPARATOR ','), '-'), '人工核对并清空 GROUP 默认商户引用后再迁移'
FROM hotel_platform.ht_tenant
WHERE tenant_type = 'GROUP' AND default_merchant_id IS NOT NULL;

-- P0-05 SINGLE ACTIVE 必须已成功初始化、存在默认商户且该商户为同租户 ACTIVE。
INSERT INTO tmp_init05_v14_p0_results
SELECT 'P0-05', 'SINGLE ACTIVE 初始化/默认商户不合规', COUNT(*),
       COALESCE(GROUP_CONCAT(t.id ORDER BY t.id SEPARATOR ','), '-'), '人工修复为 SUCCESS + 同租户 ACTIVE 默认商户，或按审批清单处置'
FROM hotel_platform.ht_tenant t
LEFT JOIN hotel_merchant.ht_merchant m
       ON m.id = t.default_merchant_id AND m.tenant_id = t.id
WHERE t.tenant_type = 'SINGLE' AND t.tenant_status = 'ACTIVE'
  AND NOT (t.init_status = 'SUCCESS' AND t.default_merchant_id IS NOT NULL
           AND m.id IS NOT NULL AND m.merchant_status = 'ACTIVE');

-- P0-06 SINGLE PENDING 仅允许“初始化中且尚无默认商户”的可恢复失败存量。
INSERT INTO tmp_init05_v14_p0_results
SELECT 'P0-06', 'SINGLE PENDING 状态组合不可迁移', COUNT(*),
       COALESCE(GROUP_CONCAT(t.id ORDER BY t.id SEPARATOR ','), '-'), '人工核对并处置：仅 PENDING/PROCESSING 且无默认商户可置 FAILED+人工重试'
FROM hotel_platform.ht_tenant t
WHERE t.tenant_type = 'SINGLE' AND t.tenant_status = 'PENDING'
  AND NOT (t.init_status IN ('PENDING', 'PROCESSING') AND t.default_merchant_id IS NULL);

-- P0-07 SINGLE 非 ACTIVE（含待映射 DISABLED）必须已成功初始化并保留合法默认商户。
INSERT INTO tmp_init05_v14_p0_results
SELECT 'P0-07', 'SINGLE SUSPENDED/CLOSED/DISABLED 未成功初始化', COUNT(*),
       COALESCE(GROUP_CONCAT(t.id ORDER BY t.id SEPARATOR ','), '-'), '人工核对处置：非 ACTIVE 租户须已 SUCCESS 且存在同租户默认商户'
FROM hotel_platform.ht_tenant t
LEFT JOIN hotel_merchant.ht_merchant m
       ON m.id = t.default_merchant_id AND m.tenant_id = t.id
WHERE t.tenant_type = 'SINGLE' AND t.tenant_status IN ('SUSPENDED', 'CLOSED', 'DISABLED')
  AND NOT (t.init_status = 'SUCCESS' AND t.default_merchant_id IS NOT NULL AND m.id IS NOT NULL);

-- P0-08 每个租户必须恰有一个 owner（且 is_owner 只允许 0/1）。
INSERT INTO tmp_init05_v14_p0_results
SELECT 'P0-08A', '每租户 is_owner=1 成员数不等于 1', COUNT(*),
       COALESCE(GROUP_CONCAT(x.tenant_id ORDER BY x.tenant_id SEPARATOR ','), '-'), '人工修复 owner 唯一性后再迁移'
FROM (
    SELECT t.id AS tenant_id
    FROM hotel_platform.ht_tenant t
    LEFT JOIN hotel_platform.ht_tenant_membership m ON m.tenant_id = t.id AND m.is_owner = 1
    GROUP BY t.id
    HAVING COUNT(m.id) <> 1
) x;

INSERT INTO tmp_init05_v14_p0_results
SELECT 'P0-08B', 'ht_tenant_membership.is_owner 非 0/1', COUNT(*),
       COALESCE(GROUP_CONCAT(id ORDER BY id SEPARATOR ','), '-'), '人工修正 owner 标记后再迁移'
FROM hotel_platform.ht_tenant_membership WHERE is_owner NOT IN (0, 1);

-- P0-09 角色名称在同一租户内不得重名（唯一键按 ai_ci 排序规则判定）。
INSERT INTO tmp_init05_v14_p0_results
SELECT 'P0-09', '同租户 ht_tenant_role.role_name 重复', COUNT(*),
       COALESCE(GROUP_CONCAT(CONCAT(x.tenant_id, ':', x.role_name) ORDER BY x.tenant_id, x.role_name SEPARATOR ','), '-'),
       '人工合并或改名重复角色后再迁移；不自动重命名'
FROM (
    SELECT tenant_id, role_name
    FROM hotel_platform.ht_tenant_role
    GROUP BY tenant_id, role_name
    HAVING COUNT(*) > 1
) x;

-- P0-10 既有唯一键的数据复核（正常应为 0）。
INSERT INTO tmp_init05_v14_p0_results
SELECT 'P0-10A', 'uk_tenant_user 重复计数', COUNT(*),
       COALESCE(GROUP_CONCAT(CONCAT(x.tenant_id, ':', x.sys_user_id) ORDER BY x.tenant_id, x.sys_user_id SEPARATOR ','), '-'),
       '人工修复成员唯一性后再迁移'
FROM (
    SELECT tenant_id, sys_user_id
    FROM hotel_platform.ht_tenant_membership
    GROUP BY tenant_id, sys_user_id HAVING COUNT(*) > 1
) x;

INSERT INTO tmp_init05_v14_p0_results
SELECT 'P0-10B', 'uk_tenant_role_code 重复计数', COUNT(*),
       COALESCE(GROUP_CONCAT(CONCAT(x.tenant_id, ':', x.role_code) ORDER BY x.tenant_id, x.role_code SEPARATOR ','), '-'),
       '人工修复角色编码唯一性后再迁移'
FROM (
    SELECT tenant_id, role_code
    FROM hotel_platform.ht_tenant_role
    GROUP BY tenant_id, role_code HAVING COUNT(*) > 1
) x;

-- P0-11/12 防止对已迁移或部分迁移的库重复执行 P1。
INSERT INTO tmp_init05_v14_p0_results
SELECT 'P0-11', 'V1.4 目标列已存在（疑似已迁移/部分迁移）', COUNT(*),
       COALESCE(GROUP_CONCAT(CONCAT(c.table_schema, '.', c.table_name, '.', c.column_name)
                            ORDER BY c.table_schema, c.table_name, c.column_name SEPARATOR ','), '-'),
       '不得重复迁移；先核对迁移记录并走备份恢复/变更评审'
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

INSERT INTO tmp_init05_v14_p0_results
SELECT 'P0-12', 'V1.4 目标唯一键已存在（疑似已迁移/部分迁移）', COUNT(*),
       COALESCE(GROUP_CONCAT(CONCAT(x.table_schema, '.', x.table_name, '.', x.index_name)
                            ORDER BY x.table_schema, x.table_name, x.index_name SEPARATOR ','), '-'),
       '不得重复迁移；先核对迁移记录并走备份恢复/变更评审'
FROM (
    SELECT DISTINCT table_schema, table_name, index_name
    FROM information_schema.statistics
    WHERE (table_schema, table_name, index_name) IN (
        ('hotel_platform', 'ht_tenant', 'uk_tenant_init_request_key'),
        ('hotel_platform', 'ht_tenant_membership', 'uk_tenant_owner_guard'),
        ('hotel_platform', 'ht_tenant_role', 'uk_tenant_role_name'),
        ('hotel_merchant', 'ht_merchant', 'uk_merchant_tenant_request'),
        ('hotel_merchant', 'ht_merchant', 'uk_merchant_tenant_default'),
        ('hotel_merchant', 'ht_store', 'uk_store_merchant_request')
    )
) x;

-- 迁移前状态证据（不参与阻断汇总）。
SELECT VERSION() AS mysql_version, @@sql_mode AS sql_mode,
       @@character_set_server AS character_set_server, @@collation_server AS collation_server,
       @@system_time_zone AS system_time_zone, UTC_TIMESTAMP(3) AS checked_at_utc;

SELECT tenant_type, tenant_status, init_status, COUNT(*) AS tenant_count
FROM hotel_platform.ht_tenant
GROUP BY tenant_type, tenant_status, init_status
ORDER BY tenant_type, tenant_status, init_status;

SELECT t.id AS tenant_id, t.tenant_type, t.tenant_status, t.init_status,
       t.default_merchant_id, m.merchant_no, m.merchant_status AS default_merchant_status
FROM hotel_platform.ht_tenant t
LEFT JOIN hotel_merchant.ht_merchant m ON m.id = t.default_merchant_id
ORDER BY t.id;

SELECT id, tenant_id, role_code, role_name, data_scope_type, role_status
FROM hotel_platform.ht_tenant_role ORDER BY tenant_id, id;

SELECT check_code, check_name, blocker_count, blocker_ids, required_action
FROM tmp_init05_v14_p0_results ORDER BY check_code;

SELECT COALESCE(SUM(blocker_count), 0) INTO @p0_blocker_total
FROM tmp_init05_v14_p0_results;

SELECT @p0_blocker_total AS blocker_total,
       IF(@p0_blocker_total = 0, 'P0_PASS', 'P0_BLOCKED') AS p0_result;
