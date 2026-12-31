-- 负向：同一租户第二个 is_default=1 商户必须被 uk_merchant_tenant_default 拒绝（预期 1062，exit 1）。
INSERT INTO hotel_merchant.ht_merchant
(id, tenant_id, merchant_no, merchant_name, merchant_status, is_default)
VALUES (2901, 101, 'M2901', '重复默认商户', 'ACTIVE', 1);
