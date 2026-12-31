-- INIT-05 DB V1.4 / P2 数据迁移与回填
-- 依据：docs/engineering/INIT-05/G1-09-缺口问题单与DB增量变更单.md §2.2 P2
-- 前置：P0 结果 P0_PASS 且 P1 已成功；本阶段在事务中执行业务数据更新，失败/核对不一致时回滚并从快照恢复。
-- 注意：P2 只做已批准确定性回填，不自动创建默认商户、不自动重命名角色、不改写审计/Outbox 历史。
SET NAMES utf8mb4;

-- P2 保护：默认商户若已有非空 request_key/hash，必须与 G1-06 固定规则一致，否则阻断人工处置。
DELIMITER $$
DROP PROCEDURE IF EXISTS tmp_init05_v14_p2_guard$$
CREATE PROCEDURE tmp_init05_v14_p2_guard()
BEGIN
    IF EXISTS (
        SELECT 1
        FROM hotel_merchant.ht_merchant m
        JOIN hotel_platform.ht_tenant t
          ON t.default_merchant_id = m.id AND t.id = m.tenant_id
        WHERE (m.request_key IS NOT NULL AND m.request_key <> CONCAT('default:', t.id))
           OR (m.request_hash IS NOT NULL
               AND m.request_hash <> SHA2(CONCAT('DEFAULT_MERCHANT|', t.id), 256))
    ) THEN
        SIGNAL SQLSTATE '45000'
            SET MESSAGE_TEXT = 'INIT05 DB V1.4 P2 blocked: default merchant request key/hash mismatch';
    END IF;
END$$
DELIMITER ;

CALL tmp_init05_v14_p2_guard();
DROP PROCEDURE tmp_init05_v14_p2_guard;

START TRANSACTION;

-- P2-1 旧租户状态 DISABLED -> SUSPENDED；仅递增版本并更新时间，不重写历史事件。
UPDATE hotel_platform.ht_tenant
SET tenant_status = 'SUSPENDED', version = version + 1, update_time = CURRENT_TIMESTAMP(3)
WHERE tenant_status = 'DISABLED';
SELECT 'P2-1 tenant DISABLED->SUSPENDED' AS step, ROW_COUNT() AS affected_rows;

-- P2-2 GROUP 租户初始化状态置 NOT_APPLICABLE（P0 已确认无默认商户）。
UPDATE hotel_platform.ht_tenant
SET init_status = 'NOT_APPLICABLE'
WHERE tenant_type = 'GROUP' AND init_status <> 'NOT_APPLICABLE';
SELECT 'P2-2 GROUP init_status->NOT_APPLICABLE' AS step, ROW_COUNT() AS affected_rows;

-- P2-3 SINGLE 合规 SUCCESS 存量补齐历史幂等 key/hash，不改 init_status/tenant_status。
UPDATE hotel_platform.ht_tenant
SET init_request_key = COALESCE(init_request_key, CONCAT('LEGACY_INIT_', id)),
    init_request_hash = COALESCE(init_request_hash, SHA2(CONCAT('LEGACY_INIT|', id), 256))
WHERE tenant_type = 'SINGLE' AND init_status = 'SUCCESS'
  AND (init_request_key IS NULL OR init_request_hash IS NULL);
SELECT 'P2-3 SINGLE SUCCESS legacy key/hash backfill' AS step, ROW_COUNT() AS affected_rows;

-- P2-4 SINGLE PENDING + PENDING/PROCESSING + 无默认商户：置可人工重试的 FAILED，不自动创建默认商户。
UPDATE hotel_platform.ht_tenant
SET init_status = 'FAILED',
    init_error_code = 'LEGACY_NOT_INITIALIZED',
    init_error_message = '历史租户未完成默认商户初始化，请联系平台管理员重试',
    init_attempt_count = 0,
    init_last_attempt_time = NULL,
    init_request_key = COALESCE(init_request_key, CONCAT('LEGACY_INIT_', id)),
    init_request_hash = COALESCE(init_request_hash, SHA2(CONCAT('LEGACY_INIT|', id), 256))
WHERE tenant_type = 'SINGLE' AND tenant_status = 'PENDING'
  AND init_status IN ('PENDING', 'PROCESSING') AND default_merchant_id IS NULL;
SELECT 'P2-4 SINGLE pending->FAILED(LEGACY_NOT_INITIALIZED)' AS step, ROW_COUNT() AS affected_rows;

-- P2-5 默认商户回填：仅 P0 对账通过的 default_merchant_id（同租户）置 is_default=1；
--      非空 key/hash 一致性已由 P2 guard 检查；不覆盖历史名称/归属，不改非默认商户的 NULL key/hash。
UPDATE hotel_merchant.ht_merchant m
JOIN hotel_platform.ht_tenant t
  ON t.default_merchant_id = m.id AND t.id = m.tenant_id
SET m.is_default = 1,
    m.request_key = COALESCE(m.request_key, CONCAT('default:', t.id)),
    m.request_hash = COALESCE(m.request_hash, SHA2(CONCAT('DEFAULT_MERCHANT|', t.id), 256))
WHERE t.default_merchant_id IS NOT NULL;
SELECT 'P2-5 default merchants flagged and keyed' AS step, ROW_COUNT() AS affected_rows;

COMMIT;

SELECT 'P2_DONE' AS p2_result;
