-- 负向：同租户角色名重复必须被 uk_tenant_role_name 拒绝（预期 1062，exit 1）。
INSERT INTO hotel_platform.ht_tenant_role
(id, tenant_id, role_code, role_name, data_scope_type, is_system, role_status)
VALUES (2902, 101, 'R_DUP_NAME', '租户管理员', 'ALL_MERCHANT', 0, 1);
