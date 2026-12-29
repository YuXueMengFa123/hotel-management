-- INIT-03 T3 夹具清理脚本：只删除 T3 专用扩展数据，保留本地基线租户/成员/角色。
-- 适用：DB V1.3 + deploy/local/init/mysql 本地初始化数据。
USE `hotel_platform`;
DELETE FROM ht_tenant_membership_role WHERE membership_id IN (2004, 2005);
DELETE FROM ht_tenant_membership WHERE id IN (2004, 2005);
DELETE FROM ht_tenant_role_permission WHERE id = 5004;
DELETE FROM ht_tenant_role WHERE id = 3004;

USE `hotel_merchant`;
DELETE FROM ht_merchant_user WHERE id IN (7001, 7002, 7003);
DELETE FROM ht_store_user WHERE id IN (8001, 8002, 8003);
DELETE FROM ht_store WHERE id IN (6001, 6002, 6003, 6004, 6005, 6006);
DELETE FROM ht_merchant WHERE id IN (5001, 5002, 5003, 5004, 5005, 5006);

USE `ry-cloud`;
DELETE FROM sys_user WHERE user_id = 9001;
