-- INIT-03 T3 合成夹具。
-- 前置：DB V1.3 空库初始化 + deploy/local/init/mysql 的本地种子（租户 1001/1002/1003、
-- sys_user 1/2、成员 2001/2002/2003、角色 3001/3002/3003）。
-- 本脚本的账号、租户、商户、门店和权限均为本地测试用合成数据，不连接生产环境。
-- 每次执行前先执行 INIT-03-T3-fixture-reset.sql，并重置 Redis 授权版本/MQ 状态。
-- 覆盖矩阵：
--   平台管理员：sys_user 1（系统 admin，*:*:*，含 hotel:platform:cross-tenant）
--   租户管理员(全商户)：membership 2001 / user1 / tenant1001 / role3001 ALL_MERCHANT
--   指定商户：membership 2002 / user1 / tenant1002 / role3002 ASSIGNED_MERCHANT
--   指定门店：membership 2003 / user2 / tenant1003 / role3003 ASSIGNED_STORE
--   普通成员：membership 2004 / user2 / tenant1001 / role3004 TENANT_MEMBER ASSIGNED_STORE
--   禁用成员关系：membership 2005 / user2 / tenant1002 (DISABLED)
--   无成员关系用户：sys_user 9001 / t3_nomember
-- 同一 sys_user 1 在 1001(ALL_MERCHANT) 与 1002(ASSIGNED_MERCHANT) 拥有不同角色范围。
USE `ry-cloud`;
INSERT INTO sys_user
  (user_id, dept_id, user_name, nick_name, user_type, email, phonenumber, sex, avatar,
   password, status, del_flag, create_by, create_time, update_by, update_time, remark)
VALUES
  (9001, 105, 't3_nomember', 'T3无成员', '00', '', '', '0', '',
   '$2a$10$7JB720yubVSZvUI0rEqK/.VqGOZTH.ulu33dHOiBE8ByOhJIrdAu2', '0', '0',
   't3-fixture', NOW(), 't3-fixture', NOW(), 'INIT-03 T3 synthetic fixture')
ON DUPLICATE KEY UPDATE
  dept_id = VALUES(dept_id), user_name = VALUES(user_name), nick_name = VALUES(nick_name),
  password = VALUES(password), status = '0', del_flag = '0', update_time = NOW();

USE `hotel_platform`;
INSERT INTO ht_tenant_role
  (id, tenant_id, role_code, role_name, data_scope_type, is_system, role_status, create_time, update_time)
VALUES
  (3004, 1001, 'TENANT_MEMBER', '普通成员', 'ASSIGNED_STORE', 0, 1, NOW(), NOW())
ON DUPLICATE KEY UPDATE
  tenant_id = VALUES(tenant_id), role_code = VALUES(role_code), role_name = VALUES(role_name),
  data_scope_type = VALUES(data_scope_type), role_status = 1, update_time = NOW();
INSERT INTO ht_tenant_role_permission
  (id, tenant_id, role_id, permission_code, create_time)
VALUES
  (5004, 1001, 3004, 'hotel:tenant:view', NOW())
ON DUPLICATE KEY UPDATE
  tenant_id = VALUES(tenant_id), role_id = VALUES(role_id),
  permission_code = VALUES(permission_code);

INSERT INTO ht_tenant_membership
  (id, tenant_id, sys_user_id, membership_status, is_owner, joined_time, create_time, update_time)
VALUES
  (2004, 1001, 2, 'ACTIVE', 0, NOW(), NOW(), NOW()),
  (2005, 1002, 2, 'DISABLED', 0, NULL, NOW(), NOW())
ON DUPLICATE KEY UPDATE
  tenant_id = VALUES(tenant_id), sys_user_id = VALUES(sys_user_id),
  membership_status = VALUES(membership_status), is_owner = VALUES(is_owner), update_time = NOW();
INSERT INTO ht_tenant_membership_role
  (id, tenant_id, membership_id, role_id, create_time)
VALUES
  (4004, 1001, 2004, 3004, NOW()),
  (4005, 1002, 2005, 3002, NOW())
ON DUPLICATE KEY UPDATE
  tenant_id = VALUES(tenant_id), membership_id = VALUES(membership_id), role_id = VALUES(role_id);

USE `hotel_merchant`;
INSERT INTO ht_merchant
  (id, tenant_id, merchant_no, merchant_name, contact_name, contact_phone, merchant_status,
   settlement_mode, commission_rate, remark, create_time, update_time)
VALUES
  (5001, 1001, 'T3A-M1', 'T3租户A商户1', 'T3A-1', NULL, 'ACTIVE', 'PLATFORM', 0.0000, 'synthetic fixture', NOW(), NOW()),
  (5002, 1001, 'T3A-M2', 'T3租户A商户2', 'T3A-2', NULL, 'ACTIVE', 'PLATFORM', 0.0000, 'synthetic fixture', NOW(), NOW()),
  (5003, 1002, 'T3B-M1', 'T3租户B商户1', 'T3B-1', NULL, 'ACTIVE', 'PLATFORM', 0.0000, 'synthetic fixture', NOW(), NOW()),
  (5004, 1002, 'T3B-M2', 'T3租户B商户2', 'T3B-2', NULL, 'ACTIVE', 'PLATFORM', 0.0000, 'synthetic fixture', NOW(), NOW()),
  (5005, 1003, 'T3C-M1', 'T3租户C商户1', 'T3C-1', NULL, 'ACTIVE', 'PLATFORM', 0.0000, 'synthetic fixture', NOW(), NOW()),
  (5006, 1003, 'T3C-M2', 'T3租户C商户2', 'T3C-2', NULL, 'ACTIVE', 'PLATFORM', 0.0000, 'synthetic fixture', NOW(), NOW())
ON DUPLICATE KEY UPDATE
  merchant_name = VALUES(merchant_name), merchant_status = 'ACTIVE', update_time = NOW();
INSERT INTO ht_store
  (id, tenant_id, merchant_id, store_no, store_name, timezone, store_status, create_time, update_time)
VALUES
  (6001, 1001, 5001, 'S1', 'T3租户A商户1门店1', 'Asia/Shanghai', 'ACTIVE', NOW(), NOW()),
  (6002, 1001, 5002, 'S1', 'T3租户A商户2门店1', 'Asia/Shanghai', 'ACTIVE', NOW(), NOW()),
  (6003, 1002, 5003, 'S1', 'T3租户B商户1门店1', 'Asia/Shanghai', 'ACTIVE', NOW(), NOW()),
  (6004, 1002, 5004, 'S1', 'T3租户B商户2门店1', 'Asia/Shanghai', 'ACTIVE', NOW(), NOW()),
  (6005, 1003, 5005, 'S1', 'T3租户C商户1门店1', 'Asia/Shanghai', 'ACTIVE', NOW(), NOW()),
  (6006, 1003, 5006, 'S1', 'T3租户C商户2门店1', 'Asia/Shanghai', 'ACTIVE', NOW(), NOW())
ON DUPLICATE KEY UPDATE
  store_name = VALUES(store_name), store_status = 'ACTIVE', update_time = NOW();
INSERT INTO ht_merchant_user
  (id, tenant_id, merchant_id, sys_user_id, employee_no, employee_name, employee_status, create_time)
VALUES
  (7001, 1001, 5001, 2, 'T3-A-NORMAL', 'T3普通成员', 'ACTIVE', NOW()),
  (7002, 1002, 5003, 1, 'T3-B-ADMIN', 'T3指定商户成员', 'ACTIVE', NOW()),
  (7003, 1002, 5004, 2, 'T3-B-DISABLED', 'T3禁用成员', 'ACTIVE', NOW())
ON DUPLICATE KEY UPDATE
  employee_status = VALUES(employee_status), employee_name = VALUES(employee_name);
INSERT INTO ht_store_user
  (id, tenant_id, merchant_id, store_id, sys_user_id, permission_type, create_time)
VALUES
  (8001, 1001, 5001, 6001, 2, 'NORMAL', NOW()),
  (8002, 1003, 5005, 6005, 2, 'NORMAL', NOW()),
  (8003, 1002, 5004, 6004, 2, 'NORMAL', NOW())
ON DUPLICATE KEY UPDATE
  tenant_id = VALUES(tenant_id), merchant_id = VALUES(merchant_id), store_id = VALUES(store_id),
  sys_user_id = VALUES(sys_user_id), permission_type = VALUES(permission_type);
