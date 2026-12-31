-- INIT-05 DB V1.4 / P0-10A、P0-10B 检测能力夹具
-- 前置（仅隔离库）：临时删除既有 uk_tenant_user、uk_tenant_role_code，以构造 P0 本应发现的重复数据。
-- 预期：P0_BLOCKED，blocker_total = 2（P0-10A=1、P0-10B=1）。
SET NAMES utf8mb4;

INSERT INTO hotel_platform.ht_tenant_membership
(id, tenant_id, sys_user_id, membership_status, is_owner)
VALUES (1910, 101, 1199, 'ACTIVE', 0);

INSERT INTO hotel_platform.ht_tenant_role
(id, tenant_id, role_code, role_name, data_scope_type, is_system, role_status)
VALUES (310, 101, 'R_TENANT_ADMIN', '重复编码角色', 'ALL_MERCHANT', 0, 1);
