-- 负向：同租户商户创建 request_key 重复必须被 uk_merchant_tenant_request 拒绝（预期 1062，exit 1）。
-- 事务未提交；mysql 客户端因错误退出时连接关闭，已执行的首条 INSERT 自动回滚。
START TRANSACTION;
INSERT INTO hotel_merchant.ht_merchant
(id, tenant_id, merchant_no, merchant_name, merchant_status, is_default, request_key)
VALUES (2904, 101, 'M2904', '首条幂等商户', 'ACTIVE', 0, 'req-dup-key-0001');
INSERT INTO hotel_merchant.ht_merchant
(id, tenant_id, merchant_no, merchant_name, merchant_status, is_default, request_key)
VALUES (2905, 101, 'M2905', '重复幂等键商户', 'ACTIVE', 0, 'req-dup-key-0001');
COMMIT;
