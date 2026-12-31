-- 负向：同商户门店创建 request_key 重复必须被 uk_store_merchant_request 拒绝（预期 1062，exit 1）。
-- 事务未提交；连接关闭自动回滚首条 INSERT。
START TRANSACTION;
INSERT INTO hotel_merchant.ht_store
(id, tenant_id, merchant_id, store_no, store_name, request_key)
VALUES (2910, 101, 201, 'S2910', '首条幂等门店', 'store-dup-key-0001');
INSERT INTO hotel_merchant.ht_store
(id, tenant_id, merchant_id, store_no, store_name, request_key)
VALUES (2911, 101, 201, 'S2911', '重复幂等键门店', 'store-dup-key-0001');
COMMIT;
