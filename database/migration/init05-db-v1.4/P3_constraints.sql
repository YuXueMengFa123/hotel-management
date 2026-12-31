-- INIT-05 DB V1.4 / P3 增加唯一约束
-- 依据：docs/engineering/INIT-05/G1-09-缺口问题单与DB增量变更单.md §2.2 P3
-- 前置：P2 已完成且回填/重复计数核对为 0；任一 ALTER 失败立即停止并回滚/从快照恢复，禁止半迁移状态投入运行。
SET NAMES utf8mb4;

-- hotel_platform
ALTER TABLE hotel_platform.ht_tenant
    ADD UNIQUE KEY uk_tenant_init_request_key (init_request_key);

ALTER TABLE hotel_platform.ht_tenant_membership
    ADD UNIQUE KEY uk_tenant_owner_guard (owner_guard);

ALTER TABLE hotel_platform.ht_tenant_role
    ADD UNIQUE KEY uk_tenant_role_name (tenant_id, role_name);

-- hotel_merchant
ALTER TABLE hotel_merchant.ht_merchant
    ADD UNIQUE KEY uk_merchant_tenant_request (tenant_id, request_key),
    ADD UNIQUE KEY uk_merchant_tenant_default (tenant_id, default_guard);

ALTER TABLE hotel_merchant.ht_store
    ADD UNIQUE KEY uk_store_merchant_request (merchant_id, request_key);

SELECT 'P3_DONE' AS p3_result, 6 AS expected_new_unique_keys;
