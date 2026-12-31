-- INIT-05 DB V1.4 / P0 阻断矩阵夹具（预期 P0_BLOCKED，blocker_total = 20）
-- 覆盖 P0-02A~E、P0-03、P0-04、P0-05、P0-06、P0-07、P0-08A、P0-08B、P0-09。
-- P0-10A/10B 受既有唯一键保护，P0-11/12 为已迁移防重入检查，均在独立场景验证，不在本夹具伪造。
SET NAMES utf8mb4;

INSERT INTO hotel_platform.ht_tenant
(id, tenant_no, tenant_name, tenant_type, tenant_status, init_status, default_merchant_id, version) VALUES
(200, 'T200', '未知租户类型', 'BAD_TYPE', 'ACTIVE', 'SUCCESS', NULL, 0),
(201, 'T201', '未知租户状态', 'SINGLE', 'WEIRD', 'PENDING', NULL, 0),
(202, 'T202', '未知初始化状态', 'SINGLE', 'ACTIVE', 'BOGUS', NULL, 0),
(203, 'T203', '成员状态未知', 'SINGLE', 'PENDING', 'PENDING', NULL, 0),
(204, 'T204', '角色范围未知', 'SINGLE', 'PENDING', 'PENDING', NULL, 0),
(205, 'T205', '默认商户缺失', 'SINGLE', 'ACTIVE', 'SUCCESS', 9999, 0),
(206, 'T206', 'GROUP带默认商户', 'GROUP', 'ACTIVE', 'SUCCESS', 2061, 0),
(207, 'T207', '默认商户跨租户', 'SINGLE', 'ACTIVE', 'SUCCESS', 2071, 0),
(208, 'T208', '被跨租户引用商户的GROUP', 'GROUP', 'ACTIVE', 'SUCCESS', NULL, 0),
(209, 'T209', '默认商户非ACTIVE', 'SINGLE', 'ACTIVE', 'SUCCESS', 2091, 0),
(210, 'T210', '待初始化却已SUCCESS', 'SINGLE', 'PENDING', 'SUCCESS', NULL, 0),
(211, 'T211', '待初始化却带默认商户', 'SINGLE', 'PENDING', 'PROCESSING', 2111, 0),
(212, 'T212', '暂停却未初始化', 'SINGLE', 'SUSPENDED', 'PENDING', NULL, 0),
(213, 'T213', 'ACTIVE成功但无默认商户', 'SINGLE', 'ACTIVE', 'SUCCESS', NULL, 0),
(214, 'T214', '两个owner', 'SINGLE', 'PENDING', 'PENDING', NULL, 0),
(215, 'T215', 'is_owner非法值', 'SINGLE', 'PENDING', 'PENDING', NULL, 0),
(216, 'T216', '同租户角色重名', 'SINGLE', 'PENDING', 'PENDING', NULL, 0),
(217, 'T217', '零owner', 'SINGLE', 'PENDING', 'PENDING', NULL, 0);

INSERT INTO hotel_platform.ht_tenant_membership
(id, tenant_id, sys_user_id, membership_status, is_owner) VALUES
(2000, 200, 3000, 'ACTIVE', 1),
(2001, 201, 3001, 'ACTIVE', 1),
(2002, 202, 3002, 'ACTIVE', 1),
(2003, 203, 3003, 'ACTIVE', 1),
(2004, 204, 3004, 'ACTIVE', 1),
(2005, 205, 3005, 'ACTIVE', 1),
(2006, 206, 3006, 'ACTIVE', 1),
(2007, 207, 3007, 'ACTIVE', 1),
(2008, 208, 3008, 'ACTIVE', 1),
(2009, 209, 3009, 'ACTIVE', 1),
(2010, 210, 3010, 'ACTIVE', 1),
(2011, 211, 3011, 'ACTIVE', 1),
(2012, 212, 3012, 'ACTIVE', 1),
(2013, 213, 3013, 'ACTIVE', 1),
(2014, 214, 3014, 'ACTIVE', 1),
(2015, 215, 3015, 'ACTIVE', 1),
(2016, 216, 3016, 'ACTIVE', 1),
(2114, 214, 3114, 'ACTIVE', 1),
(2115, 215, 3115, 'ACTIVE', 2),
(2203, 203, 3203, 'UNKNOWN_MEM', 0);

INSERT INTO hotel_platform.ht_tenant_role
(id, tenant_id, role_code, role_name, data_scope_type, is_system, role_status) VALUES
(3001, 216, 'R1', '重复角色', 'ALL_MERCHANT', 0, 1),
(3002, 216, 'R2', '重复角色', 'ALL_MERCHANT', 0, 1),
(3003, 204, 'R204', '非法范围角色', 'BAD_SCOPE', 0, 1);

INSERT INTO hotel_merchant.ht_merchant
(id, tenant_id, merchant_no, merchant_name, merchant_status) VALUES
(2061, 206, 'M2061', 'GROUP下的默认商户候选', 'ACTIVE'),
(2071, 208, 'M2071', '被跨租户引用的商户', 'ACTIVE'),
(2091, 209, 'M2091', '非ACTIVE默认商户', 'SUSPENDED'),
(2111, 211, 'M2111', 'PENDING租户的商户', 'ACTIVE');
