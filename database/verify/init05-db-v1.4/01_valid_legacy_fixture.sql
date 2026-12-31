-- INIT-05 DB V1.4 / 有效 V1.3 存量夹具（P0 必须 PASS）
-- 覆盖：GROUP ACTIVE；SINGLE ACTIVE SUCCESS 带默认商户；SINGLE PENDING 的 PENDING/PROCESSING 无默认商户；
--       SINGLE DISABLED SUCCESS 带默认商户（待映射 SUSPENDED）；SINGLE SUSPENDED/CLOSED SUCCESS 带默认商户；
--       同角色名跨租户允许；owner 恰 1；非默认历史商户/门店；以及关联关系表保持原样。
-- 仅在隔离验证库执行，不得用于生产。
SET NAMES utf8mb4;
SET time_zone = '+00:00';

INSERT INTO hotel_platform.ht_platform_config
(id, config_key, config_value, config_type, config_desc, status) VALUES
(1, 'hotel.name', 'INIT05 验证酒店', 'STRING', '验证平台配置', 1);

INSERT INTO hotel_platform.ht_city
(id, parent_id, city_code, city_name, city_level, sort_no, status) VALUES
(1, 0, '110100', '北京市', 1, 1, 1);

INSERT INTO hotel_platform.ht_tenant
(id, tenant_no, tenant_name, tenant_type, tenant_status, init_status, default_merchant_id,
 contact_name, contact_phone, version) VALUES
(100, 'T100', '集团租户', 'GROUP', 'ACTIVE', 'SUCCESS', NULL, '集团联系人', '13800000100', 7),
(101, 'T101', '单体已开通租户', 'SINGLE', 'ACTIVE', 'SUCCESS', 201, '租户甲', '13800000101', 3),
(102, 'T102', '单体待初始化租户', 'SINGLE', 'PENDING', 'PENDING', NULL, '租户乙', '13800000102', 0),
(103, 'T103', '单体初始化中租户', 'SINGLE', 'PENDING', 'PROCESSING', NULL, '租户丙', '13800000103', 0),
(104, 'T104', '单体旧禁用租户', 'SINGLE', 'DISABLED', 'SUCCESS', 205, '租户丁', '13800000104', 2),
(105, 'T105', '单体暂停租户', 'SINGLE', 'SUSPENDED', 'SUCCESS', 206, '租户戊', '13800000105', 0),
(106, 'T106', '单体关闭租户', 'SINGLE', 'CLOSED', 'SUCCESS', 207, '租户己', '13800000106', 0);

-- 让 P2 对旧 DISABLED 租户的 update_time 刷新可断言（P2 后应晚于该历史时间）。
UPDATE hotel_platform.ht_tenant
SET create_time = '2026-01-01 00:00:00.000', update_time = '2026-01-02 00:00:00.000'
WHERE id = 104;

INSERT INTO hotel_platform.ht_tenant_membership
(id, tenant_id, sys_user_id, membership_status, is_owner) VALUES
(1001, 100, 1100, 'ACTIVE', 1),
(1002, 101, 1101, 'ACTIVE', 1),
(1003, 102, 1102, 'ACTIVE', 1),
(1004, 103, 1103, 'ACTIVE', 1),
(1005, 104, 1104, 'ACTIVE', 1),
(1006, 105, 1105, 'ACTIVE', 1),
(1007, 106, 1106, 'ACTIVE', 1),
(1008, 101, 1199, 'ACTIVE', 0),
(1009, 101, 1200, 'INVITED', 0);

INSERT INTO hotel_platform.ht_tenant_role
(id, tenant_id, role_code, role_name, data_scope_type, is_system, role_status) VALUES
(300, 100, 'GROUP_OWNER', '集团管理员', 'ALL_MERCHANT', 1, 1),
(301, 101, 'R_TENANT_ADMIN', '租户管理员', 'ALL_MERCHANT', 1, 1),
(302, 101, 'R_CASHIER', '收银员', 'ASSIGNED_STORE', 0, 1),
(303, 102, 'R_TENANT_ADMIN', '租户管理员', 'ALL_MERCHANT', 1, 1);

INSERT INTO hotel_platform.ht_tenant_role_permission
(id, tenant_id, role_id, permission_code) VALUES
(401, 101, 301, 'tenant:view');

INSERT INTO hotel_platform.ht_tenant_membership_role
(id, tenant_id, membership_id, role_id) VALUES
(501, 101, 1002, 301),
(502, 101, 1008, 302);

INSERT INTO hotel_platform.ht_event_outbox
(id, tenant_id, merchant_id, store_id, operator_id, trace_id, event_id,
 aggregate_type, aggregate_id, event_type, payload, publish_status, retry_count, next_retry_time, publish_time) VALUES
(601, 101, 201, 301, 1101, 'trace-valid-1', 'evt-valid-1',
 'TENANT', '101', 'TENANT_STATUS_CHANGED', JSON_OBJECT('tenantId', 101, 'toStatus', 'ACTIVE'),
 'PENDING', 0, NULL, NULL);

INSERT INTO hotel_merchant.ht_merchant
(id, tenant_id, merchant_no, merchant_name, contact_name, contact_phone, merchant_status,
 settlement_mode, commission_rate, remark) VALUES
(201, 101, 'M201', '默认商户甲', '联系人甲', '13900000201', 'ACTIVE', 'PLATFORM', 0.0500, '默认商户'),
(202, 101, 'M202', '非默认商户甲', '联系人乙', '13900000202', 'ACTIVE', 'PLATFORM', 0.0500, '非默认'),
(203, 101, 'M203', '非默认暂停商户', '联系人丙', '13900000203', 'SUSPENDED', 'PLATFORM', 0.0500, '非默认'),
(205, 104, 'M205', '旧禁用租户默认商户', '联系人丁', '13900000205', 'ACTIVE', 'PLATFORM', 0.0500, '默认'),
(206, 105, 'M206', '暂停租户默认商户', '联系人戊', '13900000206', 'SUSPENDED', 'PLATFORM', 0.0500, '默认'),
(207, 106, 'M207', '关闭租户默认商户', '联系人己', '13900000207', 'CLOSED', 'PLATFORM', 0.0500, '默认'),
(210, 100, 'M210', '集团非默认商户', '联系人庚', '13900000210', 'ACTIVE', 'PLATFORM', 0.0500, '集团无默认商户');

INSERT INTO hotel_merchant.ht_store
(id, tenant_id, merchant_id, store_no, store_name, province_code, city_code, district_code,
 address, timezone, store_status) VALUES
(301, 101, 201, 'S201', '默认商户默认门店', '11', '110100', '110101', '北京市东城区测试路1号', 'Asia/Shanghai', 'ACTIVE'),
(302, 101, 202, 'S202', '非默认商户门店', '11', '110100', '110101', '北京市东城区测试路2号', 'Asia/Shanghai', 'ACTIVE'),
(303, 105, 206, 'S206', '暂停租户门店', '11', '110100', '110101', '北京市东城区测试路6号', 'Asia/Shanghai', 'SUSPENDED'),
(304, 104, 205, 'S205', '旧禁用租户门店', '11', '110100', '110101', '北京市东城区测试路5号', 'Asia/Shanghai', 'ACTIVE');

INSERT INTO hotel_merchant.ht_store_business_config
(id, tenant_id, store_id, merchant_id, standard_checkin_time, standard_checkout_time,
 confirm_mode, confirm_timeout_minutes, hourly_enabled, long_rent_enabled, oversell_enabled, oversell_limit, version) VALUES
(701, 101, 301, 201, '14:00:00', '12:00:00', 'MANUAL', 30, 1, 1, 0, 0, 4);

INSERT INTO hotel_merchant.ht_merchant_user
(id, tenant_id, merchant_id, sys_user_id, employee_no, employee_name, employee_status) VALUES
(801, 101, 201, 1199, 'E1199', '商户成员', 'ACTIVE');

INSERT INTO hotel_merchant.ht_store_user
(id, tenant_id, merchant_id, store_id, sys_user_id, permission_type) VALUES
(901, 101, 201, 301, 1199, 'MANAGER');

INSERT INTO hotel_merchant.ht_event_outbox
(id, tenant_id, merchant_id, store_id, operator_id, trace_id, event_id,
 aggregate_type, aggregate_id, event_type, payload, publish_status, retry_count, next_retry_time, publish_time) VALUES
(1001, 101, 201, 301, 1101, 'trace-valid-2', 'evt-valid-2',
 'MERCHANT', '201', 'DEFAULT_MERCHANT_CREATED', JSON_OBJECT('tenantId', 101, 'merchantId', 201),
 'PENDING', 0, NULL, NULL);
