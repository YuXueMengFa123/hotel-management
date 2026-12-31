-- 负向：同一租户第二个 owner 必须被 uk_tenant_owner_guard 拒绝（预期 1062，exit 1）。
INSERT INTO hotel_platform.ht_tenant_membership
(id, tenant_id, sys_user_id, membership_status, is_owner)
VALUES (1901, 101, 1901, 'ACTIVE', 1);
