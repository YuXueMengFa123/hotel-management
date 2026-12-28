-- 多商户酒店管理与预订平台数据库DDL
-- 版本：DB V1.3（全新部署版 / 完整建库脚本）
-- 基线：DB V1.2.2已评审通过的68张业务表；按租户架构扩展，不包含历史库升级或数据迁移语句。
-- 租户模型：平台 -> Tenant -> Merchant -> Store -> Room Type -> Room。
-- 租户归属：除平台全局表 ht_platform_config、ht_city、ht_room_facility 外，原65张业务表增加 tenant_id。
-- 消息模板 ht_message_template.tenant_id=0表示平台共享模板；大于0表示租户自定义模板。
-- Tenant/Membership/Role由hotel_platform服务管理；Merchant/Store仍由hotel_merchant服务管理。
-- 不建立跨Schema外键；服务间关联由业务服务校验，所有业务ID使用雪花算法或统一ID服务生成。
-- Outbox：九个业务Schema各部署一张本地表；tenant_id可空以支持租户初始化等平台级事件。
-- 执行要求：MySQL 8.0；执行账号需具备CREATE DATABASE、CREATE TABLE权限；可整文件执行。
-- 注意：本脚本会创建数据库并切换Schema；不会创建若依sys_user、sys_dict_type、sys_dict_data等系统表。
-- 注意：请先部署若依基础系统表；本脚本中的sys_user_id仅为逻辑关联，不创建外键。

SET NAMES utf8mb4;
SET FOREIGN_KEY_CHECKS = 0;

CREATE DATABASE IF NOT EXISTS `hotel_platform` DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE DATABASE IF NOT EXISTS `hotel_merchant` DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE DATABASE IF NOT EXISTS `hotel_product` DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE DATABASE IF NOT EXISTS `hotel_inventory` DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE DATABASE IF NOT EXISTS `hotel_order` DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE DATABASE IF NOT EXISTS `hotel_trade` DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE DATABASE IF NOT EXISTS `hotel_member` DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE DATABASE IF NOT EXISTS `hotel_message` DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE DATABASE IF NOT EXISTS `hotel_ops` DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;

-- ============================================================
-- Schema: hotel_platform
-- ============================================================
USE `hotel_platform`;

-- Table: ht_platform_config
CREATE TABLE ht_platform_config (
    id BIGINT NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
    config_key VARCHAR(128) NOT NULL COMMENT '配置项键名',
    config_value TEXT COMMENT '配置项值',
    config_type VARCHAR(32) NOT NULL DEFAULT 'STRING' COMMENT '配置值类型',
    config_desc VARCHAR(255) COMMENT '配置项说明',
    status TINYINT NOT NULL DEFAULT 1 COMMENT '启用状态：0-禁用，1-启用',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    update_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
        ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '最后更新时间（UTC）',
    PRIMARY KEY (id),
    UNIQUE KEY uk_config_key (config_key)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci COMMENT='平台配置';

-- Table: ht_city
CREATE TABLE ht_city (
    id BIGINT NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
    parent_id BIGINT NOT NULL DEFAULT 0 COMMENT '上级城市或父级记录ID',
    city_code VARCHAR(20) NOT NULL COMMENT '城市行政区划代码',
    city_name VARCHAR(64) NOT NULL COMMENT '城市名称',
    city_level TINYINT NOT NULL COMMENT '行政区划级别',
    sort_no INT NOT NULL DEFAULT 0 COMMENT '显示排序值',
    status TINYINT NOT NULL DEFAULT 1 COMMENT '启用状态：0-禁用，1-启用',
    PRIMARY KEY (id),
    UNIQUE KEY uk_city_code (city_code),
    KEY idx_parent_sort (parent_id, sort_no)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci COMMENT='城市信息';

-- Table: ht_tenant
CREATE TABLE ht_tenant (
    id BIGINT NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
    tenant_no VARCHAR(32) NOT NULL COMMENT '租户编号，全平台唯一',
    tenant_name VARCHAR(128) NOT NULL COMMENT '租户名称',
    tenant_type VARCHAR(16) NOT NULL DEFAULT 'SINGLE' COMMENT '租户类型：GROUP-集团；SINGLE-单体',
    tenant_status VARCHAR(20) NOT NULL DEFAULT 'PENDING' COMMENT '租户状态：PENDING/ACTIVE/SUSPENDED/CLOSED',
    init_status VARCHAR(20) NOT NULL DEFAULT 'PENDING' COMMENT '默认商户初始化状态：PENDING/PROCESSING/SUCCESS/FAILED',
    default_merchant_id BIGINT COMMENT '默认商户ID，由商户服务异步创建并回填',
    contact_name VARCHAR(64) COMMENT '租户联系人',
    contact_phone VARCHAR(32) COMMENT '租户联系电话',
    expire_time DATETIME(3) COMMENT '租户服务到期时间（UTC），为空表示不设到期时间',
    remark VARCHAR(500) COMMENT '备注信息',
    version BIGINT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    update_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '最后更新时间（UTC）',
    PRIMARY KEY (id),
    UNIQUE KEY uk_tenant_no (tenant_no),
    KEY idx_tenant_status (tenant_status, create_time),
    KEY idx_init_status (init_status, create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='租户主表';

-- Table: ht_tenant_membership
CREATE TABLE ht_tenant_membership (
    id BIGINT NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
    tenant_id BIGINT NOT NULL COMMENT '所属租户ID',
    sys_user_id BIGINT NOT NULL COMMENT '关联若依系统用户主键ID',
    membership_status VARCHAR(20) NOT NULL DEFAULT 'INVITED' COMMENT '成员状态：INVITED/ACTIVE/DISABLED/QUIT',
    is_owner TINYINT NOT NULL DEFAULT 0 COMMENT '是否租户所有者：0-否，1-是',
    joined_time DATETIME(3) COMMENT '加入租户时间（UTC）',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    update_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '最后更新时间（UTC）',
    PRIMARY KEY (id),
    UNIQUE KEY uk_tenant_user (tenant_id, sys_user_id),
    KEY idx_user_status (sys_user_id, membership_status),
    KEY idx_tenant_status (tenant_id, membership_status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='租户成员关系';

-- Table: ht_tenant_role
CREATE TABLE ht_tenant_role (
    id BIGINT NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
    tenant_id BIGINT NOT NULL COMMENT '所属租户ID',
    role_code VARCHAR(64) NOT NULL COMMENT '租户内角色编码',
    role_name VARCHAR(128) NOT NULL COMMENT '角色名称',
    data_scope_type VARCHAR(32) NOT NULL DEFAULT 'ALL_MERCHANT' COMMENT '数据范围：ALL_MERCHANT/ASSIGNED_MERCHANT/ASSIGNED_STORE',
    is_system TINYINT NOT NULL DEFAULT 0 COMMENT '是否系统内置角色：0-否，1-是',
    role_status TINYINT NOT NULL DEFAULT 1 COMMENT '角色状态：0-禁用，1-启用',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    update_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '最后更新时间（UTC）',
    PRIMARY KEY (id),
    UNIQUE KEY uk_tenant_role_code (tenant_id, role_code),
    KEY idx_tenant_status (tenant_id, role_status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='租户角色';

-- Table: ht_tenant_role_permission
CREATE TABLE ht_tenant_role_permission (
    id BIGINT NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
    tenant_id BIGINT NOT NULL COMMENT '所属租户ID',
    role_id BIGINT NOT NULL COMMENT '租户角色ID',
    permission_code VARCHAR(128) NOT NULL COMMENT '权限资源编码',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    PRIMARY KEY (id),
    UNIQUE KEY uk_role_permission (tenant_id, role_id, permission_code),
    KEY idx_tenant_role (tenant_id, role_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='租户角色权限';

-- Table: ht_tenant_membership_role
CREATE TABLE ht_tenant_membership_role (
    id BIGINT NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
    tenant_id BIGINT NOT NULL COMMENT '所属租户ID',
    membership_id BIGINT NOT NULL COMMENT '租户成员关系ID',
    role_id BIGINT NOT NULL COMMENT '租户角色ID',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    PRIMARY KEY (id),
    UNIQUE KEY uk_membership_role (membership_id, role_id),
    KEY idx_tenant_membership (tenant_id, membership_id),
    KEY idx_tenant_role (tenant_id, role_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='租户成员角色关联';

-- Table: ht_event_outbox（hotel_platform本地Outbox实例）
CREATE TABLE ht_event_outbox (
    id BIGINT NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
    tenant_id BIGINT COMMENT '租户ID；平台级事件可为空',
    merchant_id BIGINT COMMENT '商户ID；未关联商户的事件可为空',
    store_id BIGINT COMMENT '门店ID；未关联门店的事件可为空',
    operator_id BIGINT COMMENT '操作人用户ID；系统事件可为空',
    trace_id VARCHAR(128) COMMENT '请求链路追踪ID',
    event_id VARCHAR(128) NOT NULL COMMENT '本地Outbox事件唯一ID，服务内唯一',
    aggregate_type VARCHAR(64) NOT NULL COMMENT '事件聚合根类型，例如ORDER、PAYMENT、INVENTORY',
    aggregate_id VARCHAR(64) NOT NULL COMMENT '事件聚合根业务主键或业务编号',
    event_type VARCHAR(128) NOT NULL COMMENT '事件类型编码',
    payload JSON NOT NULL COMMENT '待发布业务事件完整载荷（JSON），与本地业务事务同库提交',
    publish_status VARCHAR(24) NOT NULL DEFAULT 'PENDING' COMMENT '事件发布状态：PENDING-待发布及重试；SUCCESS-已发布',
    retry_count INT NOT NULL DEFAULT 0 COMMENT '已重试次数',
    next_retry_time DATETIME(3) COMMENT '下次重试时间（UTC）',
    publish_time DATETIME(3) COMMENT '事件发布时间（UTC）',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    PRIMARY KEY (id),
    UNIQUE KEY uk_event_id (event_id),
    KEY idx_publish (publish_status, next_retry_time),
    KEY idx_tenant_create (tenant_id, create_time),
    KEY idx_aggregate (aggregate_type, aggregate_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='业务事件Outbox';

-- ============================================================
-- Schema: hotel_merchant
-- ============================================================
USE `hotel_merchant`;

-- Table: ht_merchant
CREATE TABLE ht_merchant (
    id BIGINT NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
    tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户数据隔离',
    merchant_no VARCHAR(32) NOT NULL COMMENT '商户编号',
    merchant_name VARCHAR(128) NOT NULL COMMENT '商户名称',
    contact_name VARCHAR(64) COMMENT '联系人姓名',
    contact_phone VARCHAR(32) COMMENT '联系人电话',
    merchant_status VARCHAR(20) NOT NULL DEFAULT 'PENDING' COMMENT '商户状态',
    settlement_mode VARCHAR(20) NOT NULL DEFAULT 'PLATFORM' COMMENT '商户收款模式：PLATFORM-平台统一收款；MERCHANT-商户独立收款',
    commission_rate DECIMAL(8,4) NOT NULL DEFAULT 0 COMMENT '商户默认佣金比例，按小数保存，例如0.0500表示5%',
    remark VARCHAR(500) COMMENT '备注信息',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    update_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
        ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '最后更新时间（UTC）',
    PRIMARY KEY (id),
    KEY idx_tenant_id (tenant_id),
    UNIQUE KEY uk_merchant_no (merchant_no),
    KEY idx_merchant_status (merchant_status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci COMMENT='商户主表';

-- Table: ht_store
CREATE TABLE ht_store (
    id BIGINT NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
    tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户数据隔离',
    merchant_id BIGINT NOT NULL COMMENT '所属商户ID，用于商户数据隔离',
    store_no VARCHAR(32) NOT NULL COMMENT '门店编号',
    store_name VARCHAR(128) NOT NULL COMMENT '门店名称',
    province_code VARCHAR(20) COMMENT '省级行政区划代码',
    city_code VARCHAR(20) COMMENT '城市行政区划代码',
    district_code VARCHAR(20) COMMENT '区县行政区划代码',
    address VARCHAR(255) COMMENT '地址文本',
    longitude DECIMAL(10,7) COMMENT '经度',
    latitude DECIMAL(10,7) COMMENT '纬度',
    timezone VARCHAR(64) NOT NULL DEFAULT 'Asia/Shanghai' COMMENT '门店IANA时区标识，用于当地入住日期和营业时间换算',
    store_status VARCHAR(20) NOT NULL DEFAULT 'PENDING' COMMENT '门店状态',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    update_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
        ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '最后更新时间（UTC）',
    PRIMARY KEY (id),
    KEY idx_tenant_id (tenant_id),
    UNIQUE KEY uk_merchant_store_no (merchant_id, store_no),
    KEY idx_merchant_status (merchant_id, store_status),
    KEY idx_city_status (city_code, store_status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci COMMENT='门店主表';

-- Table: ht_store_business_config
CREATE TABLE ht_store_business_config (
    id BIGINT NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
    tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户数据隔离',
    store_id BIGINT NOT NULL COMMENT '所属门店ID，用于门店维度查询和权限校验',
    merchant_id BIGINT NOT NULL COMMENT '所属商户ID，用于商户数据隔离',
    standard_checkin_time TIME NOT NULL DEFAULT '14:00:00' COMMENT '标准入住时间',
    standard_checkout_time TIME NOT NULL DEFAULT '12:00:00' COMMENT '标准退房时间',
    confirm_mode VARCHAR(20) NOT NULL DEFAULT 'MANUAL' COMMENT '订单确认模式：AUTO-自动确认；MANUAL-人工确认',
    confirm_timeout_minutes INT NOT NULL DEFAULT 30 COMMENT '人工确认超时时长（分钟）',
    hourly_enabled TINYINT NOT NULL DEFAULT 1 COMMENT '是否启用钟点房销售',
    long_rent_enabled TINYINT NOT NULL DEFAULT 1 COMMENT '是否启用长租销售',
    oversell_enabled TINYINT NOT NULL DEFAULT 0 COMMENT '是否允许超售',
    oversell_limit INT NOT NULL DEFAULT 0 COMMENT '门店级房型超售数量上限，不能增加实体房间数',
    version BIGINT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    update_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
        ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '最后更新时间（UTC）',
    PRIMARY KEY (id),
    KEY idx_tenant_id (tenant_id),
    UNIQUE KEY uk_store_config (store_id),
    KEY idx_merchant_store (merchant_id, store_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci COMMENT='门店业务配置';

-- Table: ht_merchant_user
CREATE TABLE ht_merchant_user (
    id BIGINT NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
    tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户数据隔离',
    merchant_id BIGINT NOT NULL COMMENT '所属商户ID，用于商户数据隔离',
    sys_user_id BIGINT NOT NULL COMMENT '关联若依系统用户主键ID',
    employee_no VARCHAR(32) COMMENT '员工编号',
    employee_name VARCHAR(64) COMMENT '员工姓名',
    employee_status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE' COMMENT '员工状态',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    PRIMARY KEY (id),
    KEY idx_tenant_id (tenant_id),
    UNIQUE KEY uk_merchant_user (merchant_id, sys_user_id),
    KEY idx_sys_user (sys_user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci COMMENT='商户员工关联';

-- Table: ht_store_user
CREATE TABLE ht_store_user (
    id BIGINT NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
    tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户数据隔离',
    merchant_id BIGINT NOT NULL COMMENT '所属商户ID，用于商户数据隔离',
    store_id BIGINT NOT NULL COMMENT '所属门店ID，用于门店维度查询和权限校验',
    sys_user_id BIGINT NOT NULL COMMENT '关联若依系统用户主键ID',
    permission_type VARCHAR(20) NOT NULL DEFAULT 'NORMAL' COMMENT '门店权限类型',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    PRIMARY KEY (id),
    KEY idx_tenant_id (tenant_id),
    UNIQUE KEY uk_store_user (store_id, sys_user_id),
    KEY idx_user_merchant (sys_user_id, merchant_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci COMMENT='员工门店授权';

-- Table: ht_event_outbox（hotel_merchant本地Outbox实例）
CREATE TABLE ht_event_outbox (
    id BIGINT NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
    tenant_id BIGINT COMMENT '租户ID；平台级事件可为空',
    merchant_id BIGINT COMMENT '商户ID；未关联商户的事件可为空',
    store_id BIGINT COMMENT '门店ID；未关联门店的事件可为空',
    operator_id BIGINT COMMENT '操作人用户ID；系统事件可为空',
    trace_id VARCHAR(128) COMMENT '请求链路追踪ID',
    event_id VARCHAR(128) NOT NULL COMMENT '本地Outbox事件唯一ID，服务内唯一',
    aggregate_type VARCHAR(64) NOT NULL COMMENT '事件聚合根类型，例如ORDER、PAYMENT、INVENTORY',
    aggregate_id VARCHAR(64) NOT NULL COMMENT '事件聚合根业务主键或业务编号',
    event_type VARCHAR(128) NOT NULL COMMENT '事件类型编码',
    payload JSON NOT NULL COMMENT '待发布业务事件完整载荷（JSON），与本地业务事务同库提交',
    publish_status VARCHAR(24) NOT NULL DEFAULT 'PENDING' COMMENT '事件发布状态：PENDING-待发布及重试；SUCCESS-已发布',
    retry_count INT NOT NULL DEFAULT 0 COMMENT '已重试次数',
    next_retry_time DATETIME(3) COMMENT '下次重试时间（UTC）',
    publish_time DATETIME(3) COMMENT '事件发布时间（UTC）',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    PRIMARY KEY (id),
    UNIQUE KEY uk_event_id (event_id),
    KEY idx_publish (publish_status, next_retry_time),
    KEY idx_tenant_create (tenant_id, create_time),
    KEY idx_aggregate (aggregate_type, aggregate_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='业务事件Outbox';

-- ============================================================
-- Schema: hotel_product
-- ============================================================
USE `hotel_product`;

-- Table: ht_room_type
CREATE TABLE ht_room_type (
    id BIGINT NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
    tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户数据隔离',
    merchant_id BIGINT NOT NULL COMMENT '所属商户ID，用于商户数据隔离',
    store_id BIGINT NOT NULL COMMENT '所属门店ID，用于门店维度查询和权限校验',
    room_type_no VARCHAR(32) NOT NULL COMMENT '房型编号',
    room_type_name VARCHAR(128) NOT NULL COMMENT '房型名称',
    bed_type VARCHAR(64) COMMENT '床型说明',
    area_size DECIMAL(8,2) COMMENT '房间面积（平方米）',
    max_guest_count INT NOT NULL DEFAULT 2 COMMENT '最大入住人数',
    pricing_type VARCHAR(20) NOT NULL DEFAULT 'STANDARD' COMMENT '房型默认计价类型',
    room_type_status VARCHAR(20) NOT NULL DEFAULT 'ENABLED' COMMENT '房型状态',
    description TEXT COMMENT '业务描述文本',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    update_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
        ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '最后更新时间（UTC）',
    PRIMARY KEY (id),
    KEY idx_tenant_id (tenant_id),
    UNIQUE KEY uk_store_room_type_no (store_id, room_type_no),
    KEY idx_store_status (store_id, room_type_status),
    KEY idx_merchant_store (merchant_id, store_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci COMMENT='房型';

-- Table: ht_physical_room
CREATE TABLE ht_physical_room (
    id BIGINT NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
    tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户数据隔离',
    merchant_id BIGINT NOT NULL COMMENT '所属商户ID，用于商户数据隔离',
    store_id BIGINT NOT NULL COMMENT '所属门店ID，用于门店维度查询和权限校验',
    room_type_id BIGINT NOT NULL COMMENT '关联房型主键ID',
    room_no VARCHAR(32) NOT NULL COMMENT '实体房间号',
    floor_no VARCHAR(20) COMMENT '楼层标识',
    room_status VARCHAR(20) NOT NULL DEFAULT 'AVAILABLE' COMMENT '订单房间单元状态',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    update_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
        ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '最后更新时间（UTC）',
    PRIMARY KEY (id),
    KEY idx_tenant_id (tenant_id),
    UNIQUE KEY uk_store_room_no (store_id, room_no),
    KEY idx_room_type_status (room_type_id, room_status),
    KEY idx_store_status (store_id, room_status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci COMMENT='实体房间';

-- Table: ht_room_facility
CREATE TABLE ht_room_facility (
    id BIGINT NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
    facility_name VARCHAR(64) NOT NULL COMMENT '设施名称',
    facility_category VARCHAR(32) COMMENT '设施分类',
    icon_url VARCHAR(500) COMMENT '设施图标地址',
    sort_no INT NOT NULL DEFAULT 0 COMMENT '显示排序值',
    status TINYINT NOT NULL DEFAULT 1 COMMENT '启用状态：0-禁用，1-启用',
    PRIMARY KEY (id),
    UNIQUE KEY uk_facility_name (facility_name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci COMMENT='房型设施';

-- Table: ht_room_type_facility
CREATE TABLE ht_room_type_facility (
    id BIGINT NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
    tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户数据隔离',
    room_type_id BIGINT NOT NULL COMMENT '关联房型主键ID',
    facility_id BIGINT NOT NULL COMMENT '关联设施字典主键ID',
    PRIMARY KEY (id),
    KEY idx_tenant_id (tenant_id),
    UNIQUE KEY uk_room_facility (room_type_id, facility_id),
    KEY idx_facility (facility_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci COMMENT='房型设施关联';

-- Table: ht_room_image
CREATE TABLE ht_room_image (
    id BIGINT NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
    tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户数据隔离',
    room_type_id BIGINT NOT NULL COMMENT '关联房型主键ID',
    image_url VARCHAR(500) NOT NULL COMMENT '图片存储地址',
    image_type VARCHAR(24) NOT NULL DEFAULT 'ROOM' COMMENT '图片用途类型',
    sort_no INT NOT NULL DEFAULT 0 COMMENT '显示排序值',
    is_cover TINYINT NOT NULL DEFAULT 0 COMMENT '是否封面图：0-否，1-是',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    PRIMARY KEY (id),
    KEY idx_tenant_id (tenant_id),
    KEY idx_room_sort (room_type_id, sort_no)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci COMMENT='房型图片';

-- Table: ht_room_price_rule
CREATE TABLE ht_room_price_rule (
    id BIGINT NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
    tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户数据隔离',
    merchant_id BIGINT NOT NULL COMMENT '所属商户ID，用于商户数据隔离',
    store_id BIGINT NOT NULL COMMENT '所属门店ID，用于门店维度查询和权限校验',
    room_type_id BIGINT NOT NULL COMMENT '关联房型主键ID',
    price_date DATE NOT NULL COMMENT '价格对应的门店业务日期',
    price DECIMAL(12,2) NOT NULL COMMENT '指定门店业务日期的普通住宿价格',
    currency CHAR(3) NOT NULL DEFAULT 'CNY' COMMENT '币种代码，采用ISO 4217标准，例如CNY',
    rule_type VARCHAR(20) NOT NULL DEFAULT 'DAILY' COMMENT '价格规则类型',
    status TINYINT NOT NULL DEFAULT 1 COMMENT '启用状态：0-禁用，1-启用',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    update_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
        ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '最后更新时间（UTC）',
    PRIMARY KEY (id),
    KEY idx_tenant_id (tenant_id),
    UNIQUE KEY uk_room_price_date (store_id, room_type_id, price_date, rule_type),
    KEY idx_room_date (room_type_id, price_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci COMMENT='普通房价规则';

-- Table: ht_hourly_package
CREATE TABLE ht_hourly_package (
    id BIGINT NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
    tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户数据隔离',
    merchant_id BIGINT NOT NULL COMMENT '所属商户ID，用于商户数据隔离',
    store_id BIGINT NOT NULL COMMENT '所属门店ID，用于门店维度查询和权限校验',
    room_type_id BIGINT NOT NULL COMMENT '关联房型主键ID',
    package_name VARCHAR(128) NOT NULL COMMENT '钟点套餐名称',
    duration_minutes INT NOT NULL COMMENT '钟点套餐包含的使用时长，单位分钟',
    package_price DECIMAL(12,2) NOT NULL COMMENT '钟点套餐固定售价',
    overtime_unit_minutes INT NOT NULL DEFAULT 60 COMMENT '超时计费单位时长（分钟）',
    overtime_unit_price DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '每个超时计费单位价格',
    effective_start DATE COMMENT '优惠券生效开始时间（UTC）',
    effective_end DATE COMMENT '优惠券生效结束时间（UTC）',
    status TINYINT NOT NULL DEFAULT 1 COMMENT '启用状态：0-禁用，1-启用',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    update_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
        ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '最后更新时间（UTC）',
    PRIMARY KEY (id),
    KEY idx_tenant_id (tenant_id),
    KEY idx_room_status (room_type_id, status),
    KEY idx_store_status (store_id, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci COMMENT='钟点房套餐';

-- Table: ht_hourly_price_rule
CREATE TABLE ht_hourly_price_rule (
    id BIGINT NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
    tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户数据隔离',
    merchant_id BIGINT NOT NULL COMMENT '所属商户ID，用于商户数据隔离',
    store_id BIGINT NOT NULL COMMENT '所属门店ID，用于门店维度查询和权限校验',
    room_type_id BIGINT NOT NULL COMMENT '关联房型主键ID',
    minimum_minutes INT NOT NULL DEFAULT 60 COMMENT '最短计费时长（分钟）',
    billing_unit_minutes INT NOT NULL DEFAULT 60 COMMENT '按小时计费的计费单位时长（分钟）',
    unit_price DECIMAL(12,2) NOT NULL COMMENT '按小时计费时每个计费单位的价格',
    overtime_unit_minutes INT NOT NULL DEFAULT 60 COMMENT '超时计费单位时长（分钟）',
    overtime_unit_price DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '每个超时计费单位价格',
    effective_start DATE COMMENT '优惠券生效开始时间（UTC）',
    effective_end DATE COMMENT '优惠券生效结束时间（UTC）',
    status TINYINT NOT NULL DEFAULT 1 COMMENT '启用状态：0-禁用，1-启用',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    update_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
        ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '最后更新时间（UTC）',
    PRIMARY KEY (id),
    KEY idx_tenant_id (tenant_id),
    KEY idx_room_effective (room_type_id, status, effective_start, effective_end)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci COMMENT='钟点房按小时价格规则';

-- Table: ht_long_rent_plan
CREATE TABLE ht_long_rent_plan (
    id BIGINT NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
    tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户数据隔离',
    merchant_id BIGINT NOT NULL COMMENT '所属商户ID，用于商户数据隔离',
    store_id BIGINT NOT NULL COMMENT '所属门店ID，用于门店维度查询和权限校验',
    room_type_id BIGINT NOT NULL COMMENT '关联房型主键ID',
    plan_name VARCHAR(128) NOT NULL COMMENT '长租方案名称',
    rent_cycle VARCHAR(16) NOT NULL COMMENT '长租租金计费周期，例如DAY/WEEK/MONTH，具体算法按业务规则',
    cycle_price DECIMAL(12,2) NOT NULL COMMENT '长租方案每个计费周期的租金',
    minimum_rent_cycles INT NOT NULL DEFAULT 1 COMMENT '最短租赁周期数',
    deposit_amount DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '方案约定押金金额',
    service_fee DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '方案约定服务费金额',
    utility_fee_rule VARCHAR(24) NOT NULL DEFAULT 'MANUAL' COMMENT '水电费用收取规则编码',
    early_termination_rule JSON COMMENT '提前退租费用及结算规则配置（JSON）',
    renewal_allowed TINYINT NOT NULL DEFAULT 1 COMMENT '是否允许续租',
    effective_start DATE COMMENT '优惠券生效开始时间（UTC）',
    effective_end DATE COMMENT '优惠券生效结束时间（UTC）',
    status TINYINT NOT NULL DEFAULT 1 COMMENT '启用状态：0-禁用，1-启用',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    update_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
        ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '最后更新时间（UTC）',
    PRIMARY KEY (id),
    KEY idx_tenant_id (tenant_id),
    KEY idx_room_status (room_type_id, status),
    KEY idx_store_status (store_id, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci COMMENT='长租方案';

-- Table: ht_room_type_sale_config
CREATE TABLE ht_room_type_sale_config (
    id BIGINT NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
    tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户数据隔离',
    merchant_id BIGINT NOT NULL COMMENT '所属商户ID，用于商户数据隔离',
    store_id BIGINT NOT NULL COMMENT '所属门店ID，用于门店维度查询和权限校验',
    room_type_id BIGINT NOT NULL COMMENT '关联房型主键ID',
    sale_enabled TINYINT NOT NULL DEFAULT 1 COMMENT '是否允许销售',
    standard_enabled TINYINT NOT NULL DEFAULT 1 COMMENT '是否启用普通住宿销售',
    hourly_enabled TINYINT NOT NULL DEFAULT 0 COMMENT '是否启用钟点房销售',
    long_rent_enabled TINYINT NOT NULL DEFAULT 0 COMMENT '是否启用长租销售',
    oversell_enabled TINYINT NOT NULL DEFAULT 0 COMMENT '是否允许超售',
    oversell_limit INT NOT NULL DEFAULT 0 COMMENT '该房型销售配置的超售数量上限',
    min_advance_minutes INT NOT NULL DEFAULT 0 COMMENT '最短提前预订时长（分钟）',
    max_advance_days INT NOT NULL DEFAULT 365 COMMENT '最远可提前预订天数',
    version BIGINT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    PRIMARY KEY (id),
    KEY idx_tenant_id (tenant_id),
    UNIQUE KEY uk_room_sale_config (room_type_id),
    KEY idx_store_enabled (store_id, sale_enabled)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci COMMENT='房型销售配置';

-- Table: ht_event_outbox（hotel_product本地Outbox实例）
CREATE TABLE ht_event_outbox (
    id BIGINT NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
    tenant_id BIGINT COMMENT '租户ID；平台级事件可为空',
    merchant_id BIGINT COMMENT '商户ID；未关联商户的事件可为空',
    store_id BIGINT COMMENT '门店ID；未关联门店的事件可为空',
    operator_id BIGINT COMMENT '操作人用户ID；系统事件可为空',
    trace_id VARCHAR(128) COMMENT '请求链路追踪ID',
    event_id VARCHAR(128) NOT NULL COMMENT '本地Outbox事件唯一ID，服务内唯一',
    aggregate_type VARCHAR(64) NOT NULL COMMENT '事件聚合根类型，例如ORDER、PAYMENT、INVENTORY',
    aggregate_id VARCHAR(64) NOT NULL COMMENT '事件聚合根业务主键或业务编号',
    event_type VARCHAR(128) NOT NULL COMMENT '事件类型编码',
    payload JSON NOT NULL COMMENT '待发布业务事件完整载荷（JSON），与本地业务事务同库提交',
    publish_status VARCHAR(24) NOT NULL DEFAULT 'PENDING' COMMENT '事件发布状态：PENDING-待发布及重试；SUCCESS-已发布',
    retry_count INT NOT NULL DEFAULT 0 COMMENT '已重试次数',
    next_retry_time DATETIME(3) COMMENT '下次重试时间（UTC）',
    publish_time DATETIME(3) COMMENT '事件发布时间（UTC）',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    PRIMARY KEY (id),
    UNIQUE KEY uk_event_id (event_id),
    KEY idx_publish (publish_status, next_retry_time),
    KEY idx_tenant_create (tenant_id, create_time),
    KEY idx_aggregate (aggregate_type, aggregate_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='业务事件Outbox';

-- ============================================================
-- Schema: hotel_inventory
-- ============================================================
USE `hotel_inventory`;

-- Table: ht_room_type_day_inventory
CREATE TABLE ht_room_type_day_inventory (
    id BIGINT NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
    tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户数据隔离',
    merchant_id BIGINT NOT NULL COMMENT '所属商户ID，用于商户数据隔离',
    store_id BIGINT NOT NULL COMMENT '所属门店ID，用于门店维度查询和权限校验',
    room_type_id BIGINT NOT NULL COMMENT '关联房型主键ID',
    inventory_date DATE NOT NULL COMMENT '库存对应的门店业务日期',
    physical_total INT NOT NULL DEFAULT 0 COMMENT '该房型在该门店业务日期对应的实体房间总数',
    manual_adjustment INT NOT NULL DEFAULT 0 COMMENT '人工调整库存数量，可正向或负向调整',
    oversell_limit INT NOT NULL DEFAULT 0 COMMENT '该房型该日期生效的超售额度',
    locked_qty INT NOT NULL DEFAULT 0 COMMENT '当前已预占、尚未转为已售的库存数量',
    sold_qty INT NOT NULL DEFAULT 0 COMMENT '当前已确认销售的库存数量',
    available_qty INT NOT NULL DEFAULT 0 COMMENT '当前可继续销售的库存数量，按库存规则原子维护',
    version BIGINT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    update_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
        ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '最后更新时间（UTC）',
    PRIMARY KEY (id),
    KEY idx_tenant_id (tenant_id),
    UNIQUE KEY uk_room_date (store_id, room_type_id, inventory_date),
    KEY idx_date (inventory_date),
    KEY idx_merchant_store_date (merchant_id, store_id, inventory_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci COMMENT='房型日库存';

-- Table: ht_room_type_time_inventory
CREATE TABLE ht_room_type_time_inventory (
    id BIGINT NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
    tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户数据隔离',
    merchant_id BIGINT NOT NULL COMMENT '所属商户ID，用于商户数据隔离',
    store_id BIGINT NOT NULL COMMENT '所属门店ID，用于门店维度查询和权限校验',
    room_type_id BIGINT NOT NULL COMMENT '关联房型主键ID',
    slot_start DATETIME(3) NOT NULL COMMENT '时间槽开始时间（UTC）',
    slot_end DATETIME(3) NOT NULL COMMENT '时间槽结束时间（UTC）',
    physical_total INT NOT NULL DEFAULT 0 COMMENT '该时间槽可供销售的实体房间容量',
    oversell_limit INT NOT NULL DEFAULT 0 COMMENT '该时间槽允许的额外超售数量',
    locked_qty INT NOT NULL DEFAULT 0 COMMENT '该时间槽已预占数量',
    sold_qty INT NOT NULL DEFAULT 0 COMMENT '该时间槽已确认销售数量',
    available_qty INT NOT NULL DEFAULT 0 COMMENT '该时间槽当前可售数量',
    version BIGINT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    update_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
        ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '最后更新时间（UTC）',
    PRIMARY KEY (id),
    KEY idx_tenant_id (tenant_id),
    UNIQUE KEY uk_room_slot (store_id, room_type_id, slot_start, slot_end),
    KEY idx_slot_start (store_id, slot_start)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci COMMENT='钟点房时间槽库存';

-- Table: ht_inventory_lock
CREATE TABLE ht_inventory_lock (
    id BIGINT NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
    tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户数据隔离',
    lock_no VARCHAR(64) NOT NULL COMMENT '库存锁定业务编号',
    order_id BIGINT NOT NULL COMMENT '关联订单主键ID',
    order_no VARCHAR(64) NOT NULL COMMENT '订单编号',
    merchant_id BIGINT NOT NULL COMMENT '所属商户ID，用于商户数据隔离',
    store_id BIGINT NOT NULL COMMENT '所属门店ID，用于门店维度查询和权限校验',
    lock_status VARCHAR(20) NOT NULL COMMENT '库存锁定状态：LOCKED-已锁定；CONFIRMED-已转已售；RELEASED-已释放；EXPIRED-已过期',
    expire_time DATETIME(3) NOT NULL COMMENT '库存预占锁定过期时间（UTC），到期后由任务按幂等规则释放',
    release_time DATETIME(3) COMMENT '库存释放时间（UTC）',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    update_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
        ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '最后更新时间（UTC）',
    PRIMARY KEY (id),
    KEY idx_tenant_id (tenant_id),
    UNIQUE KEY uk_lock_no (lock_no),
    KEY idx_order (order_id),
    KEY idx_expire (lock_status, expire_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci COMMENT='库存锁定主表';

-- Table: ht_inventory_lock_item
CREATE TABLE ht_inventory_lock_item (
    id BIGINT NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
    tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户数据隔离',
    lock_id BIGINT NOT NULL COMMENT '关联库存锁定主表主键ID',
    order_item_id BIGINT NOT NULL COMMENT '关联订单房型明细主键ID',
    order_room_id BIGINT DEFAULT NULL COMMENT '关联订单房间单元主键ID',
    room_type_id BIGINT NOT NULL COMMENT '关联房型主键ID',
    inventory_type VARCHAR(20) NOT NULL COMMENT '库存类型：DAY-按日库存；TIME_SLOT-钟点时间槽库存',
    inventory_date DATE DEFAULT NULL COMMENT '库存对应的门店业务日期',
    slot_start DATETIME(3) DEFAULT NULL COMMENT '时间槽开始时间（UTC）',
    slot_end DATETIME(3) DEFAULT NULL COMMENT '时间槽结束时间（UTC）',
    lock_qty INT NOT NULL COMMENT '本明细锁定的库存数量',
    lock_status VARCHAR(20) NOT NULL COMMENT '库存锁定状态',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    PRIMARY KEY (id),
    KEY idx_tenant_id (tenant_id),
    KEY idx_lock (lock_id),
    KEY idx_order_item (order_item_id),
    KEY idx_room_date (room_type_id, inventory_date),
    KEY idx_time_slot (room_type_id, slot_start, slot_end)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci COMMENT='库存锁定明细';

-- Table: ht_inventory_change_log
CREATE TABLE ht_inventory_change_log (
    id BIGINT NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
    tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户数据隔离',
    business_no VARCHAR(64) NOT NULL COMMENT '关联业务编号',
    idempotency_key VARCHAR(128) NOT NULL COMMENT '库存变更幂等键，防止同一业务动作重复扣增库存',
    merchant_id BIGINT NOT NULL COMMENT '所属商户ID，用于商户数据隔离',
    store_id BIGINT NOT NULL COMMENT '所属门店ID，用于门店维度查询和权限校验',
    room_type_id BIGINT NOT NULL COMMENT '关联房型主键ID',
    inventory_date DATE DEFAULT NULL COMMENT '库存对应的门店业务日期',
    change_type VARCHAR(24) NOT NULL COMMENT '库存变更业务类型，例如锁定、确认、释放、人工调整',
    change_qty INT NOT NULL COMMENT '本次库存变更数量，正负表示增减方向',
    before_available INT NOT NULL COMMENT '变更前可售库存数量',
    after_available INT NOT NULL COMMENT '变更后可售库存数量',
    order_id BIGINT DEFAULT NULL COMMENT '关联订单主键ID',
    operator_id BIGINT DEFAULT NULL COMMENT '操作人用户ID',
    remark VARCHAR(500) COMMENT '备注信息',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    PRIMARY KEY (id),
    KEY idx_tenant_id (tenant_id),
    UNIQUE KEY uk_idempotency (idempotency_key),
    KEY idx_room_date (room_type_id, inventory_date),
    KEY idx_business_no (business_no)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci COMMENT='库存变更流水';

-- Table: ht_room_resource_lock
CREATE TABLE ht_room_resource_lock (
    id BIGINT NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
    tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户数据隔离',
    physical_room_id BIGINT NOT NULL COMMENT '已分配的实体房间ID，未排房时为空',
    lock_owner VARCHAR(64) NOT NULL COMMENT '资源锁持有者标识',
    lock_expire_time DATETIME(3) NOT NULL COMMENT '资源锁过期时间（UTC）',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    PRIMARY KEY (id),
    KEY idx_tenant_id (tenant_id),
    UNIQUE KEY uk_physical_room (physical_room_id),
    KEY idx_expire (lock_expire_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci COMMENT='实体房间资源锁';

-- Table: ht_room_occupancy
CREATE TABLE ht_room_occupancy (
    id BIGINT NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
    tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户数据隔离',
    merchant_id BIGINT NOT NULL COMMENT '所属商户ID，用于商户数据隔离',
    store_id BIGINT NOT NULL COMMENT '所属门店ID，用于门店维度查询和权限校验',
    physical_room_id BIGINT NOT NULL COMMENT '已分配的实体房间ID，未排房时为空',
    order_id BIGINT NOT NULL COMMENT '关联订单主键ID',
    order_room_id BIGINT NOT NULL COMMENT '关联订单房间单元主键ID',
    start_at DATETIME(3) NOT NULL COMMENT '实体房间占用开始时间（UTC），左闭区间',
    end_at DATETIME(3) NOT NULL COMMENT '实体房间占用结束时间（UTC），右开区间',
    occupancy_type VARCHAR(20) NOT NULL COMMENT '房间占用类型：普通住宿、钟点房或长租',
    occupancy_status VARCHAR(20) NOT NULL COMMENT '排期状态；冲突检查应覆盖有效预订及在住状态',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    update_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
        ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '最后更新时间（UTC）',
    PRIMARY KEY (id),
    KEY idx_tenant_id (tenant_id),
    KEY idx_room_period (physical_room_id, start_at, end_at),
    KEY idx_order_room (order_room_id),
    KEY idx_store_status (store_id, occupancy_status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci COMMENT='实体房间排期';

-- Table: ht_inventory_reconcile_record
CREATE TABLE ht_inventory_reconcile_record (
    id BIGINT NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
    tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户数据隔离',
    reconcile_no VARCHAR(64) NOT NULL COMMENT '对账业务编号',
    store_id BIGINT NOT NULL COMMENT '所属门店ID，用于门店维度查询和权限校验',
    room_type_id BIGINT NOT NULL COMMENT '关联房型主键ID',
    inventory_date DATE NOT NULL COMMENT '库存对应的门店业务日期',
    calculated_available INT NOT NULL COMMENT '根据实体房间、锁定及已售数据计算出的可售库存',
    stored_available INT NOT NULL COMMENT '库存日历表中当前保存的可售库存',
    difference_qty INT NOT NULL COMMENT '计算可售库存与存储可售库存的差值',
    reconcile_status VARCHAR(20) NOT NULL COMMENT '对账处理状态',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    PRIMARY KEY (id),
    KEY idx_tenant_id (tenant_id),
    UNIQUE KEY uk_reconcile_no (reconcile_no),
    KEY idx_room_date (room_type_id, inventory_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci COMMENT='库存对账记录';

-- Table: ht_event_outbox（hotel_inventory本地Outbox实例）
CREATE TABLE ht_event_outbox (
    id BIGINT NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
    tenant_id BIGINT COMMENT '租户ID；平台级事件可为空',
    merchant_id BIGINT COMMENT '商户ID；未关联商户的事件可为空',
    store_id BIGINT COMMENT '门店ID；未关联门店的事件可为空',
    operator_id BIGINT COMMENT '操作人用户ID；系统事件可为空',
    trace_id VARCHAR(128) COMMENT '请求链路追踪ID',
    event_id VARCHAR(128) NOT NULL COMMENT '本地Outbox事件唯一ID，服务内唯一',
    aggregate_type VARCHAR(64) NOT NULL COMMENT '事件聚合根类型，例如ORDER、PAYMENT、INVENTORY',
    aggregate_id VARCHAR(64) NOT NULL COMMENT '事件聚合根业务主键或业务编号',
    event_type VARCHAR(128) NOT NULL COMMENT '事件类型编码',
    payload JSON NOT NULL COMMENT '待发布业务事件完整载荷（JSON），与本地业务事务同库提交',
    publish_status VARCHAR(24) NOT NULL DEFAULT 'PENDING' COMMENT '事件发布状态：PENDING-待发布及重试；SUCCESS-已发布',
    retry_count INT NOT NULL DEFAULT 0 COMMENT '已重试次数',
    next_retry_time DATETIME(3) COMMENT '下次重试时间（UTC）',
    publish_time DATETIME(3) COMMENT '事件发布时间（UTC）',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    PRIMARY KEY (id),
    UNIQUE KEY uk_event_id (event_id),
    KEY idx_publish (publish_status, next_retry_time),
    KEY idx_tenant_create (tenant_id, create_time),
    KEY idx_aggregate (aggregate_type, aggregate_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='业务事件Outbox';

-- ============================================================
-- Schema: hotel_order
-- ============================================================
USE `hotel_order`;

-- Table: ht_order
CREATE TABLE ht_order (
    id BIGINT NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
    tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户数据隔离',
    order_no VARCHAR(64) NOT NULL COMMENT '订单编号',
    merchant_id BIGINT NOT NULL COMMENT '所属商户ID，用于商户数据隔离',
    store_id BIGINT NOT NULL COMMENT '所属门店ID，用于门店维度查询和权限校验',
    member_id BIGINT DEFAULT NULL COMMENT '关联会员主键ID',
    order_type VARCHAR(20) NOT NULL COMMENT '订单类型：普通住宿、钟点房或长租',
    order_status VARCHAR(24) NOT NULL COMMENT '订单主状态',
    pay_status VARCHAR(24) NOT NULL DEFAULT 'UNPAID' COMMENT '订单支付状态',
    refund_status VARCHAR(24) NOT NULL DEFAULT 'NONE' COMMENT '订单退款状态',
    stay_status VARCHAR(24) NOT NULL DEFAULT 'NOT_CHECKED_IN' COMMENT '订单入住状态',
    currency CHAR(3) NOT NULL DEFAULT 'CNY' COMMENT '币种代码，采用ISO 4217标准，例如CNY',
    total_amount DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '订单优惠前总金额',
    discount_amount DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '订单总优惠金额',
    payable_amount DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '订单优惠及调整后应付金额',
    paid_amount DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '订单累计实付金额',
    refund_amount DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '订单累计成功退款金额',
    deposit_amount DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '订单应收押金金额',
    collect_mode VARCHAR(20) NOT NULL COMMENT '订单收款模式快照：PLATFORM-平台统一收款；MERCHANT-商户独立收款',
    confirm_mode_snapshot VARCHAR(20) NOT NULL COMMENT '下单时门店订单确认策略快照：AUTO或MANUAL',
    check_in_snapshot TIME COMMENT '下单时门店标准入住时间快照（门店当地时间）',
    check_out_snapshot TIME COMMENT '下单时门店标准退房时间快照（门店当地时间）',
    expire_time DATETIME(3) COMMENT '订单待支付或待确认的业务过期时间（UTC）',
    remark VARCHAR(500) COMMENT '备注信息',
    version BIGINT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    update_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
        ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '最后更新时间（UTC）',
    PRIMARY KEY (id),
    KEY idx_tenant_id (tenant_id),
    UNIQUE KEY uk_order_no (order_no),
    KEY idx_merchant_store_time (merchant_id, store_id, create_time),
    KEY idx_member_time (member_id, create_time),
    KEY idx_store_status_time (store_id, order_status, create_time),
    KEY idx_expire_status (order_status, expire_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci COMMENT='订单主表';

-- Table: ht_order_item
CREATE TABLE ht_order_item (
    id BIGINT NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
    tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户数据隔离',
    order_id BIGINT NOT NULL COMMENT '关联订单主键ID',
    order_no VARCHAR(64) NOT NULL COMMENT '订单编号',
    merchant_id BIGINT NOT NULL COMMENT '所属商户ID，用于商户数据隔离',
    store_id BIGINT NOT NULL COMMENT '所属门店ID，用于门店维度查询和权限校验',
    room_type_id BIGINT NOT NULL COMMENT '关联房型主键ID',
    room_type_name_snapshot VARCHAR(128) NOT NULL COMMENT '下单时房型名称快照',
    pricing_mode VARCHAR(20) NOT NULL COMMENT '该房型明细计价模式：普通住宿、钟点套餐、按小时或长租',
    quantity INT NOT NULL COMMENT '该房型明细预订房间数量',
    stay_start DATETIME(3) NOT NULL COMMENT '预订入住开始时间（UTC）',
    stay_end DATETIME(3) NOT NULL COMMENT '预订退房结束时间（UTC）',
    unit_price DECIMAL(12,2) NOT NULL COMMENT '该房型明细计价单位单价',
    subtotal DECIMAL(12,2) NOT NULL COMMENT '该房型明细优惠前金额小计',
    discount_amount DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '按订单优惠分摊规则分配至本明细的优惠金额',
    payable_amount DECIMAL(12,2) NOT NULL COMMENT '该房型明细优惠分摊后的应付金额',
    price_snapshot JSON COMMENT '下单时价格规则、计价明细及计算结果快照（JSON）',
    oversell_snapshot INT NOT NULL DEFAULT 0 COMMENT '下单时生效的超售配置快照',
    item_status VARCHAR(24) NOT NULL DEFAULT 'NORMAL' COMMENT '订单房型明细状态',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    update_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
        ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '最后更新时间（UTC）',
    PRIMARY KEY (id),
    KEY idx_tenant_id (tenant_id),
    KEY idx_order (order_id),
    KEY idx_store_room_type (store_id, room_type_id),
    KEY idx_stay_period (store_id, stay_start, stay_end)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci COMMENT='订单房型明细';

-- Table: ht_order_room
CREATE TABLE ht_order_room (
    id BIGINT NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
    tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户数据隔离',
    order_id BIGINT NOT NULL COMMENT '关联订单主键ID',
    order_item_id BIGINT NOT NULL COMMENT '关联订单房型明细主键ID',
    room_seq INT NOT NULL COMMENT '同一订单房型明细下的房间单元序号',
    physical_room_id BIGINT DEFAULT NULL COMMENT '已分配实体房间ID；未完成排房时为空',
    room_status VARCHAR(24) NOT NULL DEFAULT 'RESERVED' COMMENT '房间单元状态，独立于订单主状态',
    check_in_time DATETIME(3) COMMENT '实际入住时间（UTC）',
    check_out_time DATETIME(3) COMMENT '实际退房时间（UTC）',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    update_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
        ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '最后更新时间（UTC）',
    PRIMARY KEY (id),
    KEY idx_tenant_id (tenant_id),
    UNIQUE KEY uk_item_seq (order_item_id, room_seq),
    KEY idx_order (order_id),
    KEY idx_physical_room (physical_room_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci COMMENT='订单房间单元';

-- Table: ht_guest
CREATE TABLE ht_guest (
    id BIGINT NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
    tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户数据隔离',
    merchant_id BIGINT NOT NULL COMMENT '所属商户ID，用于商户数据隔离',
    member_id BIGINT DEFAULT NULL COMMENT '关联会员主键ID',
    guest_name VARCHAR(64) NOT NULL COMMENT '住客姓名',
    gender VARCHAR(16) COMMENT '住客性别（按业务约定编码）',
    mobile_encrypted VARBINARY(512) COMMENT '住客手机号密文，采用应用层加密保存',
    id_type VARCHAR(24) COMMENT '身份证件类型',
    id_no_encrypted VARBINARY(512) COMMENT '住客证件号码密文，采用应用层加密保存',
    id_no_masked VARCHAR(64) COMMENT '脱敏后的证件号码，仅用于展示',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    update_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
        ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '最后更新时间（UTC）',
    PRIMARY KEY (id),
    KEY idx_tenant_id (tenant_id),
    KEY idx_member (member_id),
    KEY idx_merchant_name (merchant_id, guest_name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci COMMENT='住客资料';

-- Table: ht_order_room_guest
CREATE TABLE ht_order_room_guest (
    id BIGINT NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
    tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户数据隔离',
    order_id BIGINT NOT NULL COMMENT '关联订单主键ID',
    order_room_id BIGINT NOT NULL COMMENT '关联订单房间单元主键ID',
    guest_id BIGINT DEFAULT NULL COMMENT '关联住客资料主键ID',
    guest_source VARCHAR(24) NOT NULL COMMENT '入住人来源：MEMBER_PROFILE-选择会员常用住客资料；MANUAL-现场手工录入',
    guest_name_snapshot VARCHAR(64) NOT NULL COMMENT '登记当时的入住人姓名快照，避免住客档案变更影响历史订单',
    mobile_encrypted_snapshot VARBINARY(512) COMMENT '登记当时的手机号密文快照',
    id_type_snapshot VARCHAR(24) COMMENT '下单或入住时保存的证件类型快照',
    id_no_encrypted_snapshot VARBINARY(512) COMMENT '登记当时的证件号码密文快照',
    id_no_masked_snapshot VARCHAR(64) COMMENT '登记当时的脱敏证件号码快照',
    is_primary TINYINT NOT NULL DEFAULT 0 COMMENT '是否该房间单元的主要入住人：0-否，1-是',
    check_in_status VARCHAR(20) NOT NULL DEFAULT 'NOT_CHECKED_IN' COMMENT '入住人办理入住状态',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    update_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
        ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '最后更新时间（UTC）',
    PRIMARY KEY (id),
    KEY idx_tenant_id (tenant_id),
    KEY idx_order_room (order_room_id),
    KEY idx_guest (guest_id),
    KEY idx_order (order_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci COMMENT='订单入住人关联';

-- Table: ht_order_status_log
CREATE TABLE ht_order_status_log (
    id BIGINT NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
    tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户数据隔离',
    order_id BIGINT NOT NULL COMMENT '关联订单主键ID',
    order_no VARCHAR(64) NOT NULL COMMENT '订单编号',
    status_type VARCHAR(24) NOT NULL COMMENT '状态维度：订单主状态、支付状态、退款状态或入住状态',
    old_status VARCHAR(24) COMMENT '变更前状态',
    new_status VARCHAR(24) NOT NULL COMMENT '变更后状态',
    operator_type VARCHAR(20) NOT NULL COMMENT '操作来源类型：平台、商户员工、住客或系统任务',
    operator_id BIGINT COMMENT '操作人用户ID',
    reason VARCHAR(500) COMMENT '状态变更原因或处理说明',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    PRIMARY KEY (id),
    KEY idx_tenant_id (tenant_id),
    KEY idx_order_time (order_id, create_time),
    KEY idx_order_no (order_no)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci COMMENT='订单状态流水';

-- Table: ht_order_cancel
CREATE TABLE ht_order_cancel (
    id BIGINT NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
    tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户数据隔离',
    order_id BIGINT NOT NULL COMMENT '关联订单主键ID',
    order_no VARCHAR(64) NOT NULL COMMENT '订单编号',
    cancel_no VARCHAR(64) NOT NULL COMMENT '取消业务编号',
    cancel_type VARCHAR(24) NOT NULL COMMENT '取消类型，例如整单取消、明细取消或房间单元取消',
    cancel_reason VARCHAR(500) COMMENT '取消原因',
    cancel_operator_id BIGINT COMMENT '取消操作人用户ID',
    cancel_status VARCHAR(24) NOT NULL COMMENT '取消处理状态',
    refund_amount DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '本次取消业务预计或关联的退款金额',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    update_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
        ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '最后更新时间（UTC）',
    PRIMARY KEY (id),
    KEY idx_tenant_id (tenant_id),
    UNIQUE KEY uk_cancel_no (cancel_no),
    KEY idx_order (order_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci COMMENT='订单取消记录';

-- Table: ht_order_checkin
CREATE TABLE ht_order_checkin (
    id BIGINT NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
    tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户数据隔离',
    checkin_no VARCHAR(64) NOT NULL COMMENT '入住登记业务编号',
    order_id BIGINT NOT NULL COMMENT '关联订单主键ID',
    order_room_id BIGINT NOT NULL COMMENT '关联订单房间单元主键ID',
    physical_room_id BIGINT COMMENT '本次入住实际分配的实体房间ID',
    checkin_time DATETIME(3) NOT NULL COMMENT '实际办理入住时间（UTC）',
    operator_id BIGINT COMMENT '操作人用户ID',
    remark VARCHAR(500) COMMENT '备注信息',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    PRIMARY KEY (id),
    KEY idx_tenant_id (tenant_id),
    UNIQUE KEY uk_checkin_no (checkin_no),
    KEY idx_order_room (order_room_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci COMMENT='入住登记';

-- Table: ht_order_checkout
CREATE TABLE ht_order_checkout (
    id BIGINT NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
    tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户数据隔离',
    checkout_no VARCHAR(64) NOT NULL COMMENT '退房登记业务编号',
    order_id BIGINT NOT NULL COMMENT '关联订单主键ID',
    order_room_id BIGINT NOT NULL COMMENT '关联订单房间单元主键ID',
    checkout_time DATETIME(3) NOT NULL COMMENT '实际办理退房时间（UTC）',
    overtime_amount DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '退房时计算的超时费用金额',
    other_amount DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '退房时产生的其他费用金额',
    operator_id BIGINT COMMENT '操作人用户ID',
    remark VARCHAR(500) COMMENT '备注信息',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    PRIMARY KEY (id),
    KEY idx_tenant_id (tenant_id),
    UNIQUE KEY uk_checkout_no (checkout_no),
    KEY idx_order_room (order_room_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci COMMENT='退房登记';

-- Table: ht_order_room_change
CREATE TABLE ht_order_room_change (
    id BIGINT NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
    tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户数据隔离',
    change_no VARCHAR(64) NOT NULL COMMENT '换房业务编号',
    order_id BIGINT NOT NULL COMMENT '关联订单主键ID',
    order_room_id BIGINT NOT NULL COMMENT '关联订单房间单元主键ID',
    old_physical_room_id BIGINT COMMENT '换房前分配的实体房间ID',
    new_physical_room_id BIGINT NOT NULL COMMENT '换房后分配的实体房间ID',
    change_reason VARCHAR(500) COMMENT '换房原因',
    change_status VARCHAR(24) NOT NULL COMMENT '换房记录处理状态',
    operator_id BIGINT COMMENT '操作人用户ID',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    update_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
        ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '最后更新时间（UTC）',
    PRIMARY KEY (id),
    KEY idx_tenant_id (tenant_id),
    UNIQUE KEY uk_change_no (change_no),
    KEY idx_order_room (order_room_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci COMMENT='换房记录';

-- Table: ht_long_rent_order
CREATE TABLE ht_long_rent_order (
    id BIGINT NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
    tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户数据隔离',
    long_rent_no VARCHAR(64) NOT NULL COMMENT '长租合同业务编号',
    order_id BIGINT NOT NULL COMMENT '关联订单主键ID',
    order_room_id BIGINT NOT NULL COMMENT '该长租合同对应的订单房间单元ID，一间房一个长租扩展',
    merchant_id BIGINT NOT NULL COMMENT '所属商户ID，用于商户数据隔离',
    store_id BIGINT NOT NULL COMMENT '所属门店ID，用于门店维度查询和权限校验',
    room_type_id BIGINT NOT NULL COMMENT '关联房型主键ID',
    long_rent_plan_id BIGINT NOT NULL COMMENT '关联长租方案主键ID',
    rent_start_date DATE NOT NULL COMMENT '租赁开始日期，包含该日期',
    original_rent_end_date DATE NOT NULL COMMENT '合同初始租赁结束日期，不包含该日期',
    current_rent_end_date DATE NOT NULL COMMENT '续租后当前租赁结束日期，不包含该日期',
    rent_cycle VARCHAR(16) NOT NULL COMMENT '租金计费周期',
    cycle_price DECIMAL(12,2) NOT NULL COMMENT '租金周期单价',
    deposit_amount DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '该订单房间单元长租合同约定的押金总额',
    deposit_paid_amount DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '该长租房间单元已实际收取押金金额',
    deposit_refunded_amount DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '该长租房间单元累计已退还押金金额',
    rent_status VARCHAR(24) NOT NULL COMMENT '长租合同状态，取值见长租状态字典',
    next_bill_date DATE COMMENT '下一期账单生成或应收日期',
    version BIGINT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    update_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
        ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '最后更新时间（UTC）',
    PRIMARY KEY (id),
    KEY idx_tenant_id (tenant_id),
    UNIQUE KEY uk_long_rent_no (long_rent_no),
    UNIQUE KEY uk_order_room (order_room_id),
    KEY idx_order (order_id),
    KEY idx_store_status (store_id, rent_status),
    KEY idx_next_bill (rent_status, next_bill_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci COMMENT='长租订单扩展';

-- Table: ht_long_rent_bill
CREATE TABLE ht_long_rent_bill (
    id BIGINT NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
    tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户数据隔离',
    bill_no VARCHAR(64) NOT NULL COMMENT '长租账单编号',
    long_rent_order_id BIGINT NOT NULL COMMENT '关联长租订单扩展主键ID',
    order_id BIGINT NOT NULL COMMENT '关联订单主键ID',
    bill_period_start DATE NOT NULL COMMENT '本账单计费周期开始日期，包含该日期',
    bill_period_end DATE NOT NULL COMMENT '本账单计费周期结束日期，不包含该日期',
    rent_amount DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '本账单周期租金金额',
    service_amount DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '本账单周期服务费金额',
    utility_amount DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '本账单周期水电费用金额',
    other_amount DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '本账单周期其他费用金额',
    discount_amount DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '本账单优惠金额',
    payable_amount DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '本账单应付金额',
    paid_amount DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '本账单累计已收金额',
    bill_status VARCHAR(24) NOT NULL COMMENT '账单状态',
    due_date DATE NOT NULL COMMENT '账单应付截止日期',
    paid_time DATETIME(3) COMMENT '该账单最后一次或全部结清的支付完成时间（UTC）',
    version BIGINT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    update_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
        ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '最后更新时间（UTC）',
    PRIMARY KEY (id),
    KEY idx_tenant_id (tenant_id),
    UNIQUE KEY uk_bill_no (bill_no),
    KEY idx_long_rent_period (long_rent_order_id, bill_period_start),
    KEY idx_bill_due (bill_status, due_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci COMMENT='长租账单';

-- Table: ht_long_rent_bill_detail
CREATE TABLE ht_long_rent_bill_detail (
    id BIGINT NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
    tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户数据隔离',
    bill_id BIGINT NOT NULL COMMENT '关联长租账单主键ID',
    fee_type VARCHAR(24) NOT NULL COMMENT '费用类型',
    fee_name VARCHAR(128) NOT NULL COMMENT '费用名称',
    quantity DECIMAL(12,3) NOT NULL DEFAULT 1 COMMENT '费用计量数量，单位由费用类型决定',
    unit_price DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '该费用项目的计量单价',
    amount DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '该费用项目金额',
    remark VARCHAR(500) COMMENT '备注信息',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    PRIMARY KEY (id),
    KEY idx_tenant_id (tenant_id),
    KEY idx_bill (bill_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci COMMENT='长租账单明细';

-- Table: ht_long_rent_renewal
CREATE TABLE ht_long_rent_renewal (
    id BIGINT NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
    tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户数据隔离',
    renewal_no VARCHAR(64) NOT NULL COMMENT '续租业务编号',
    long_rent_order_id BIGINT NOT NULL COMMENT '关联长租订单扩展主键ID',
    old_end_date DATE NOT NULL COMMENT '续租前租期结束日期（不含）',
    new_end_date DATE NOT NULL COMMENT '续租后租期结束日期（不含）',
    renewal_cycle VARCHAR(16) NOT NULL COMMENT '本次续租周期',
    renewal_amount DECIMAL(12,2) NOT NULL COMMENT '本次续租产生的应收金额',
    deposit_adjust_amount DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '本次续租产生的押金补收或退还调整金额',
    renewal_status VARCHAR(24) NOT NULL COMMENT '续租业务处理状态',
    payment_order_id BIGINT COMMENT '关联支付单ID',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    update_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
        ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '最后更新时间（UTC）',
    PRIMARY KEY (id),
    KEY idx_tenant_id (tenant_id),
    UNIQUE KEY uk_renewal_no (renewal_no),
    KEY idx_long_rent (long_rent_order_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci COMMENT='长租续租记录';

-- Table: ht_long_rent_termination
CREATE TABLE ht_long_rent_termination (
    id BIGINT NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
    tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户数据隔离',
    termination_no VARCHAR(64) NOT NULL COMMENT '退租业务编号',
    long_rent_order_id BIGINT NOT NULL COMMENT '关联长租订单扩展主键ID',
    apply_time DATETIME(3) NOT NULL COMMENT '退租申请时间（UTC）',
    expected_checkout_date DATE NOT NULL COMMENT '申请预计退房日期',
    actual_checkout_time DATETIME(3) COMMENT '长租住客实际交还房间时间（UTC）',
    original_end_date DATE NOT NULL COMMENT '退租前合同约定结束日期（不含）',
    refund_rent_amount DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '退租结算中应退还的剩余租金金额',
    penalty_amount DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '提前退租违约金金额',
    utility_amount DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '本期水电费用金额',
    other_fee_amount DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '退租结算产生的其他应扣费用金额',
    deposit_amount DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '退租结算时确认的押金总额',
    deposit_deduction_amount DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '退租结算中从押金抵扣的费用金额',
    deposit_refund_amount DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '扣除应扣费用后最终应退押金金额',
    termination_status VARCHAR(24) NOT NULL COMMENT '退租业务处理状态',
    remark VARCHAR(500) COMMENT '备注信息',
    operator_id BIGINT COMMENT '操作人用户ID',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    update_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
        ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '最后更新时间（UTC）',
    PRIMARY KEY (id),
    KEY idx_tenant_id (tenant_id),
    UNIQUE KEY uk_termination_no (termination_no),
    KEY idx_long_rent (long_rent_order_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci COMMENT='长租退租记录';

-- Table: ht_event_outbox（hotel_order本地Outbox实例）
CREATE TABLE ht_event_outbox (
    id BIGINT NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
    tenant_id BIGINT COMMENT '租户ID；平台级事件可为空',
    merchant_id BIGINT COMMENT '商户ID；未关联商户的事件可为空',
    store_id BIGINT COMMENT '门店ID；未关联门店的事件可为空',
    operator_id BIGINT COMMENT '操作人用户ID；系统事件可为空',
    trace_id VARCHAR(128) COMMENT '请求链路追踪ID',
    event_id VARCHAR(128) NOT NULL COMMENT '本地Outbox事件唯一ID，服务内唯一',
    aggregate_type VARCHAR(64) NOT NULL COMMENT '事件聚合根类型，例如ORDER、PAYMENT、INVENTORY',
    aggregate_id VARCHAR(64) NOT NULL COMMENT '事件聚合根业务主键或业务编号',
    event_type VARCHAR(128) NOT NULL COMMENT '事件类型编码',
    payload JSON NOT NULL COMMENT '待发布业务事件完整载荷（JSON），与本地业务事务同库提交',
    publish_status VARCHAR(24) NOT NULL DEFAULT 'PENDING' COMMENT '事件发布状态：PENDING-待发布及重试；SUCCESS-已发布',
    retry_count INT NOT NULL DEFAULT 0 COMMENT '已重试次数',
    next_retry_time DATETIME(3) COMMENT '下次重试时间（UTC）',
    publish_time DATETIME(3) COMMENT '事件发布时间（UTC）',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    PRIMARY KEY (id),
    UNIQUE KEY uk_event_id (event_id),
    KEY idx_publish (publish_status, next_retry_time),
    KEY idx_tenant_create (tenant_id, create_time),
    KEY idx_aggregate (aggregate_type, aggregate_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='业务事件Outbox';

-- ============================================================
-- Schema: hotel_trade
-- ============================================================
USE `hotel_trade`;

-- Table: ht_payment_order
CREATE TABLE ht_payment_order (
    id BIGINT NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
    tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户数据隔离',
    payment_no VARCHAR(64) NOT NULL COMMENT '支付单编号',
    order_id BIGINT NOT NULL COMMENT '关联订单主键ID',
    order_no VARCHAR(64) NOT NULL COMMENT '订单编号',
    merchant_id BIGINT NOT NULL COMMENT '所属商户ID，用于商户数据隔离',
    store_id BIGINT NOT NULL COMMENT '所属门店ID，用于门店维度查询和权限校验',
    payment_type VARCHAR(24) NOT NULL COMMENT '支付用途类型，例如订单房费、长租租金、押金或账单',
    collect_mode VARCHAR(20) NOT NULL COMMENT '本支付单收款模式快照：PLATFORM或MERCHANT',
    pay_channel VARCHAR(24) COMMENT '支付渠道类型',
    currency CHAR(3) NOT NULL DEFAULT 'CNY' COMMENT '币种代码，采用ISO 4217标准，例如CNY',
    payment_amount DECIMAL(12,2) NOT NULL COMMENT '本次支付单请求支付金额',
    payment_status VARCHAR(24) NOT NULL COMMENT '支付单状态：UNPAID/PENDING/SUCCESS/FAILED等，具体以支付状态字典为准',
    channel_trade_no VARCHAR(128) COMMENT '支付渠道返回的交易单号',
    success_time DATETIME(3) COMMENT '业务成功时间（UTC）',
    expire_time DATETIME(3) COMMENT '支付单有效期截止时间（UTC）',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    update_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
        ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '最后更新时间（UTC）',
    PRIMARY KEY (id),
    KEY idx_tenant_id (tenant_id),
    UNIQUE KEY uk_payment_no (payment_no),
    KEY idx_order (order_id),
    KEY idx_channel_trade (channel_trade_no),
    KEY idx_status_time (payment_status, create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci COMMENT='支付单';

-- Table: ht_payment_transaction
CREATE TABLE ht_payment_transaction (
    id BIGINT NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
    tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户数据隔离',
    payment_order_id BIGINT NOT NULL COMMENT '关联支付单ID',
    payment_no VARCHAR(64) NOT NULL COMMENT '支付单编号',
    channel_transaction_no VARCHAR(128) NOT NULL COMMENT '渠道侧支付交易流水号',
    transaction_amount DECIMAL(12,2) NOT NULL COMMENT '该笔渠道交易实际金额',
    transaction_status VARCHAR(24) NOT NULL COMMENT '渠道支付流水处理状态',
    channel_response JSON COMMENT '支付渠道响应报文快照（JSON）',
    success_time DATETIME(3) COMMENT '业务成功时间（UTC）',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    PRIMARY KEY (id),
    KEY idx_tenant_id (tenant_id),
    UNIQUE KEY uk_channel_transaction (channel_transaction_no),
    KEY idx_payment_order (payment_order_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci COMMENT='支付流水';

-- Table: ht_refund_order
CREATE TABLE ht_refund_order (
    id BIGINT NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
    tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户数据隔离',
    refund_no VARCHAR(64) NOT NULL COMMENT '退款单编号',
    payment_order_id BIGINT NOT NULL COMMENT '关联支付单ID',
    payment_no VARCHAR(64) NOT NULL COMMENT '支付单编号',
    order_id BIGINT NOT NULL COMMENT '关联订单主键ID',
    order_no VARCHAR(64) NOT NULL COMMENT '订单编号',
    refund_amount DECIMAL(12,2) NOT NULL COMMENT '本退款单申请退款金额',
    refund_reason VARCHAR(500) COMMENT '退款原因',
    refund_status VARCHAR(24) NOT NULL COMMENT '退款单状态：PROCESSING/SUCCESS/FAILED等，具体以退款状态字典为准',
    channel_refund_no VARCHAR(128) COMMENT '支付渠道返回的退款单号',
    success_time DATETIME(3) COMMENT '业务成功时间（UTC）',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    update_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
        ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '最后更新时间（UTC）',
    PRIMARY KEY (id),
    KEY idx_tenant_id (tenant_id),
    UNIQUE KEY uk_refund_no (refund_no),
    UNIQUE KEY uk_channel_refund (channel_refund_no),
    KEY idx_order (order_id),
    KEY idx_payment (payment_order_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci COMMENT='退款单';

-- Table: ht_callback_record
CREATE TABLE ht_callback_record (
    id BIGINT NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
    tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户数据隔离',
    channel VARCHAR(24) NOT NULL COMMENT '消息发送渠道',
    callback_id VARCHAR(128) NOT NULL COMMENT '支付渠道回调唯一标识，用于回调幂等',
    business_no VARCHAR(64) COMMENT '关联业务编号',
    payload_hash CHAR(64) NOT NULL COMMENT '回调原始报文摘要，用于内容校验和去重',
    callback_status VARCHAR(24) NOT NULL COMMENT '支付渠道回调处理状态',
    process_count INT NOT NULL DEFAULT 0 COMMENT '回调累计处理次数',
    last_error VARCHAR(1000) COMMENT '最近一次错误信息',
    received_time DATETIME(3) NOT NULL COMMENT '渠道回调接收时间（UTC）',
    processed_time DATETIME(3) COMMENT '处理完成时间（UTC）',
    PRIMARY KEY (id),
    KEY idx_tenant_id (tenant_id),
    UNIQUE KEY uk_channel_callback (channel, callback_id),
    KEY idx_business_no (business_no),
    KEY idx_status_time (callback_status, received_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci COMMENT='支付渠道回调记录';

-- Table: ht_merchant_account
CREATE TABLE ht_merchant_account (
    id BIGINT NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
    tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户数据隔离',
    merchant_id BIGINT NOT NULL COMMENT '所属商户ID，用于商户数据隔离',
    currency CHAR(3) NOT NULL DEFAULT 'CNY' COMMENT '币种代码，采用ISO 4217标准，例如CNY',
    available_balance DECIMAL(18,2) NOT NULL DEFAULT 0 COMMENT '商户账户可用余额',
    frozen_balance DECIMAL(18,2) NOT NULL DEFAULT 0 COMMENT '商户账户冻结余额',
    settled_balance DECIMAL(18,2) NOT NULL DEFAULT 0 COMMENT '账户累计已结算金额（累计统计口径，不等同可用余额）',
    version BIGINT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    update_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
        ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '最后更新时间（UTC）',
    PRIMARY KEY (id),
    KEY idx_tenant_id (tenant_id),
    UNIQUE KEY uk_merchant_currency (merchant_id, currency)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci COMMENT='商户账户';

-- Table: ht_account_ledger
CREATE TABLE ht_account_ledger (
    id BIGINT NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
    tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户数据隔离',
    ledger_no VARCHAR(64) NOT NULL COMMENT '账户流水业务编号',
    merchant_id BIGINT NOT NULL COMMENT '所属商户ID，用于商户数据隔离',
    account_id BIGINT NOT NULL COMMENT '关联商户资金账户主键ID',
    business_type VARCHAR(24) NOT NULL COMMENT '关联业务类型',
    business_no VARCHAR(64) NOT NULL COMMENT '关联业务编号',
    direction VARCHAR(12) NOT NULL COMMENT '资金方向：IN-入账；OUT-出账',
    amount DECIMAL(18,2) NOT NULL COMMENT '本次账本资金变动金额，结合direction确定增减方向',
    balance_after DECIMAL(18,2) NOT NULL COMMENT '本次流水入账后账户余额快照',
    idempotency_key VARCHAR(128) NOT NULL COMMENT '账本记账幂等键，全局或账户范围内必须唯一',
    remark VARCHAR(500) COMMENT '备注信息',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    PRIMARY KEY (id),
    KEY idx_tenant_id (tenant_id),
    UNIQUE KEY uk_ledger_no (ledger_no),
    UNIQUE KEY uk_ledger_idempotency (idempotency_key),
    KEY idx_merchant_time (merchant_id, create_time),
    KEY idx_business (business_type, business_no)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci COMMENT='商户账户流水';

-- Table: ht_commission_rule
CREATE TABLE ht_commission_rule (
    id BIGINT NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
    tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户数据隔离',
    merchant_id BIGINT NOT NULL COMMENT '所属商户ID，用于商户数据隔离',
    store_id BIGINT DEFAULT NULL COMMENT '所属门店ID，用于门店维度查询和权限校验',
    commission_rate DECIMAL(8,4) NOT NULL COMMENT '该佣金规则的佣金比例，按小数保存',
    effective_start DATETIME(3) NOT NULL COMMENT '佣金规则生效开始时间（UTC）',
    effective_end DATETIME(3) COMMENT '佣金规则生效结束时间（UTC）',
    rule_status TINYINT NOT NULL DEFAULT 1 COMMENT '佣金规则状态',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    PRIMARY KEY (id),
    KEY idx_tenant_id (tenant_id),
    KEY idx_merchant_effective (merchant_id, effective_start, effective_end)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci COMMENT='佣金规则';

-- Table: ht_commission_detail
CREATE TABLE ht_commission_detail (
    id BIGINT NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
    tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户数据隔离',
    commission_no VARCHAR(64) NOT NULL COMMENT '佣金明细业务编号',
    order_id BIGINT NOT NULL COMMENT '关联订单主键ID',
    order_no VARCHAR(64) NOT NULL COMMENT '订单编号',
    merchant_id BIGINT NOT NULL COMMENT '所属商户ID，用于商户数据隔离',
    store_id BIGINT NOT NULL COMMENT '所属门店ID，用于门店维度查询和权限校验',
    commission_base_amount DECIMAL(12,2) NOT NULL COMMENT '本笔佣金计算基数金额',
    commission_rate DECIMAL(8,4) NOT NULL COMMENT '本笔佣金计算时采用的比例快照',
    commission_amount DECIMAL(12,2) NOT NULL COMMENT '本笔订单应计佣金金额',
    settlement_status VARCHAR(24) NOT NULL COMMENT '该笔佣金的结算状态',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    PRIMARY KEY (id),
    KEY idx_tenant_id (tenant_id),
    UNIQUE KEY uk_commission_no (commission_no),
    UNIQUE KEY uk_order_commission (order_id),
    KEY idx_merchant_status (merchant_id, settlement_status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci COMMENT='佣金明细';

-- Table: ht_settlement_order
CREATE TABLE ht_settlement_order (
    id BIGINT NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
    tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户数据隔离',
    settlement_no VARCHAR(64) NOT NULL COMMENT '结算单编号',
    merchant_id BIGINT NOT NULL COMMENT '所属商户ID，用于商户数据隔离',
    currency CHAR(3) NOT NULL DEFAULT 'CNY' COMMENT '币种代码，采用ISO 4217标准，例如CNY',
    gross_amount DECIMAL(18,2) NOT NULL DEFAULT 0 COMMENT '结算周期内收入总额',
    commission_amount DECIMAL(18,2) NOT NULL DEFAULT 0 COMMENT '结算周期内应扣佣金总额',
    refund_amount DECIMAL(18,2) NOT NULL DEFAULT 0 COMMENT '结算周期内应扣退款总额',
    payable_amount DECIMAL(18,2) NOT NULL DEFAULT 0 COMMENT '扣除佣金及退款后的应结算金额',
    settlement_status VARCHAR(24) NOT NULL COMMENT '商户结算单状态',
    period_start DATE NOT NULL COMMENT '本结算单统计周期开始日期（含）',
    period_end DATE NOT NULL COMMENT '本结算单统计周期结束日期（不含）',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    update_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
        ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '最后更新时间（UTC）',
    PRIMARY KEY (id),
    KEY idx_tenant_id (tenant_id),
    UNIQUE KEY uk_settlement_no (settlement_no),
    KEY idx_merchant_period (merchant_id, period_start, period_end)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci COMMENT='商户结算单';

-- Table: ht_settlement_detail
CREATE TABLE ht_settlement_detail (
    id BIGINT NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
    tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户数据隔离',
    settlement_id BIGINT NOT NULL COMMENT '关联结算单主键ID',
    business_type VARCHAR(24) NOT NULL COMMENT '关联业务类型',
    business_no VARCHAR(64) NOT NULL COMMENT '关联业务编号',
    income_amount DECIMAL(18,2) NOT NULL DEFAULT 0 COMMENT '该结算明细对应的收入金额',
    commission_amount DECIMAL(18,2) NOT NULL DEFAULT 0 COMMENT '该结算明细对应的佣金金额',
    refund_amount DECIMAL(18,2) NOT NULL DEFAULT 0 COMMENT '该结算明细对应的退款金额',
    payable_amount DECIMAL(18,2) NOT NULL DEFAULT 0 COMMENT '该结算明细最终应结算金额',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    PRIMARY KEY (id),
    KEY idx_tenant_id (tenant_id),
    UNIQUE KEY uk_settlement_business (settlement_id, business_type, business_no),
    KEY idx_business (business_type, business_no)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci COMMENT='结算明细';

-- Table: ht_withdrawal_order
CREATE TABLE ht_withdrawal_order (
    id BIGINT NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
    tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户数据隔离',
    withdrawal_no VARCHAR(64) NOT NULL COMMENT '提现业务编号',
    merchant_id BIGINT NOT NULL COMMENT '所属商户ID，用于商户数据隔离',
    account_id BIGINT NOT NULL COMMENT '关联商户资金账户主键ID',
    withdrawal_amount DECIMAL(18,2) NOT NULL COMMENT '商户申请提现金额',
    fee_amount DECIMAL(18,2) NOT NULL DEFAULT 0 COMMENT '本次提现手续费金额',
    actual_amount DECIMAL(18,2) NOT NULL COMMENT '扣除手续费后实际支付金额',
    withdrawal_status VARCHAR(24) NOT NULL COMMENT '商户提现单状态',
    bank_account_snapshot JSON COMMENT '提现收款账户信息快照（JSON）',
    audit_operator_id BIGINT COMMENT '提现审核人用户ID',
    audit_time DATETIME(3) COMMENT '提现审核时间（UTC）',
    paid_time DATETIME(3) COMMENT '提现款项实际支付完成时间（UTC）',
    fail_reason VARCHAR(500) COMMENT '消息发送失败原因',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    update_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
        ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '最后更新时间（UTC）',
    PRIMARY KEY (id),
    KEY idx_tenant_id (tenant_id),
    UNIQUE KEY uk_withdrawal_no (withdrawal_no),
    KEY idx_merchant_status (merchant_id, withdrawal_status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci COMMENT='商户提现单';

-- Table: ht_trade_reconcile_record
CREATE TABLE ht_trade_reconcile_record (
    id BIGINT NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
    tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户数据隔离',
    reconcile_no VARCHAR(64) NOT NULL COMMENT '对账业务编号',
    reconcile_type VARCHAR(24) NOT NULL COMMENT '交易对账类型',
    channel VARCHAR(24) COMMENT '消息发送渠道',
    business_date DATE NOT NULL COMMENT '对账业务日期',
    local_amount DECIMAL(18,2) NOT NULL DEFAULT 0 COMMENT '平台本地账务金额',
    channel_amount DECIMAL(18,2) NOT NULL DEFAULT 0 COMMENT '支付渠道账务金额',
    difference_amount DECIMAL(18,2) NOT NULL DEFAULT 0 COMMENT '平台与渠道金额差异',
    reconcile_status VARCHAR(24) NOT NULL COMMENT '交易对账处理状态',
    detail_json JSON COMMENT '审计详情（JSON）',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    PRIMARY KEY (id),
    KEY idx_tenant_id (tenant_id),
    UNIQUE KEY uk_reconcile_no (reconcile_no),
    KEY idx_date_status (business_date, reconcile_status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci COMMENT='交易对账记录';

-- Table: ht_event_outbox（hotel_trade本地Outbox实例）
CREATE TABLE ht_event_outbox (
    id BIGINT NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
    tenant_id BIGINT COMMENT '租户ID；平台级事件可为空',
    merchant_id BIGINT COMMENT '商户ID；未关联商户的事件可为空',
    store_id BIGINT COMMENT '门店ID；未关联门店的事件可为空',
    operator_id BIGINT COMMENT '操作人用户ID；系统事件可为空',
    trace_id VARCHAR(128) COMMENT '请求链路追踪ID',
    event_id VARCHAR(128) NOT NULL COMMENT '本地Outbox事件唯一ID，服务内唯一',
    aggregate_type VARCHAR(64) NOT NULL COMMENT '事件聚合根类型，例如ORDER、PAYMENT、INVENTORY',
    aggregate_id VARCHAR(64) NOT NULL COMMENT '事件聚合根业务主键或业务编号',
    event_type VARCHAR(128) NOT NULL COMMENT '事件类型编码',
    payload JSON NOT NULL COMMENT '待发布业务事件完整载荷（JSON），与本地业务事务同库提交',
    publish_status VARCHAR(24) NOT NULL DEFAULT 'PENDING' COMMENT '事件发布状态：PENDING-待发布及重试；SUCCESS-已发布',
    retry_count INT NOT NULL DEFAULT 0 COMMENT '已重试次数',
    next_retry_time DATETIME(3) COMMENT '下次重试时间（UTC）',
    publish_time DATETIME(3) COMMENT '事件发布时间（UTC）',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    PRIMARY KEY (id),
    UNIQUE KEY uk_event_id (event_id),
    KEY idx_publish (publish_status, next_retry_time),
    KEY idx_tenant_create (tenant_id, create_time),
    KEY idx_aggregate (aggregate_type, aggregate_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='业务事件Outbox';

-- ============================================================
-- Schema: hotel_member
-- ============================================================
USE `hotel_member`;

-- Table: ht_member
CREATE TABLE ht_member (
    id BIGINT NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
    tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户数据隔离',
    member_no VARCHAR(64) NOT NULL COMMENT '会员编号',
    sys_user_id BIGINT DEFAULT NULL COMMENT '关联若依系统用户主键ID',
    nickname VARCHAR(64) COMMENT '会员昵称',
    mobile_encrypted VARBINARY(512) COMMENT '住客手机号密文，使用受控密钥加密保存',
    mobile_masked VARCHAR(32) COMMENT '脱敏后的手机号，仅用于展示',
    member_status VARCHAR(20) NOT NULL DEFAULT 'NORMAL' COMMENT '会员状态',
    level_id BIGINT DEFAULT NULL COMMENT '关联会员等级主键ID',
    register_time DATETIME(3) NOT NULL COMMENT '会员注册时间（UTC）',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    update_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
        ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '最后更新时间（UTC）',
    PRIMARY KEY (id),
    KEY idx_tenant_id (tenant_id),
    UNIQUE KEY uk_member_no (member_no),
    UNIQUE KEY uk_sys_user (sys_user_id),
    KEY idx_mobile_masked (mobile_masked)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci COMMENT='会员';

-- Table: ht_member_level
CREATE TABLE ht_member_level (
    id BIGINT NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
    tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户数据隔离',
    level_code VARCHAR(32) NOT NULL COMMENT '会员等级编码',
    level_name VARCHAR(64) NOT NULL COMMENT '会员等级名称',
    level_value INT NOT NULL COMMENT '会员等级数值',
    discount_rate DECIMAL(8,4) NOT NULL DEFAULT 1 COMMENT '该会员等级适用的折扣比例，按小数保存',
    status TINYINT NOT NULL DEFAULT 1 COMMENT '启用状态：0-禁用，1-启用',
    PRIMARY KEY (id),
    KEY idx_tenant_id (tenant_id),
    UNIQUE KEY uk_level_code (level_code),
    UNIQUE KEY uk_level_value (level_value)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci COMMENT='会员等级';

-- Table: ht_member_level_rule
CREATE TABLE ht_member_level_rule (
    id BIGINT NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
    tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户数据隔离',
    level_id BIGINT NOT NULL COMMENT '关联会员等级主键ID',
    min_growth_value BIGINT NOT NULL DEFAULT 0 COMMENT '等级成长值下限',
    max_growth_value BIGINT COMMENT '等级成长值上限',
    effective_start DATETIME(3) COMMENT '会员等级成长规则生效开始时间（UTC）',
    effective_end DATETIME(3) COMMENT '会员等级成长规则生效结束时间（UTC）',
    PRIMARY KEY (id),
    KEY idx_tenant_id (tenant_id),
    KEY idx_level (level_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci COMMENT='会员等级规则';

-- Table: ht_coupon_template
CREATE TABLE ht_coupon_template (
    id BIGINT NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
    tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户数据隔离',
    coupon_code VARCHAR(64) NOT NULL COMMENT '优惠券模板编码',
    coupon_name VARCHAR(128) NOT NULL COMMENT '优惠券名称',
    coupon_type VARCHAR(24) NOT NULL COMMENT '优惠券类型',
    discount_amount DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '固定金额优惠券的优惠面额',
    discount_rate DECIMAL(8,4) NOT NULL DEFAULT 1 COMMENT '折扣类优惠券的折扣比例',
    min_order_amount DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '优惠券可使用的最低订单金额门槛',
    max_discount_amount DECIMAL(12,2) COMMENT '折扣类优惠券允许的最高优惠金额',
    total_quantity INT NOT NULL COMMENT '该优惠券模板计划发行总数量',
    received_quantity INT NOT NULL DEFAULT 0 COMMENT '该优惠券模板已成功发放数量',
    effective_type VARCHAR(20) NOT NULL COMMENT '优惠券有效期计算方式，例如固定起止时间或领取后有效天数',
    effective_days INT COMMENT '领取后有效天数；仅在相对有效期模式下使用',
    effective_start DATETIME(3) COMMENT '优惠券生效开始时间（UTC）',
    effective_end DATETIME(3) COMMENT '优惠券生效结束时间（UTC）',
    status TINYINT NOT NULL DEFAULT 1 COMMENT '启用状态：0-禁用，1-启用',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    PRIMARY KEY (id),
    KEY idx_tenant_id (tenant_id),
    UNIQUE KEY uk_coupon_code (coupon_code),
    KEY idx_status_period (status, effective_start, effective_end)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci COMMENT='优惠券模板';

-- Table: ht_member_coupon
CREATE TABLE ht_member_coupon (
    id BIGINT NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
    tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户数据隔离',
    coupon_no VARCHAR(64) NOT NULL COMMENT '会员优惠券实例编号',
    coupon_template_id BIGINT NOT NULL COMMENT '关联优惠券模板主键ID',
    member_id BIGINT NOT NULL COMMENT '关联会员主键ID',
    coupon_status VARCHAR(24) NOT NULL COMMENT '会员优惠券状态',
    receive_time DATETIME(3) NOT NULL COMMENT '优惠券领取时间（UTC）',
    effective_start DATETIME(3) NOT NULL COMMENT '优惠券生效开始时间（UTC）',
    effective_end DATETIME(3) NOT NULL COMMENT '优惠券生效结束时间（UTC）',
    used_order_id BIGINT COMMENT '核销该优惠券的订单ID',
    used_time DATETIME(3) COMMENT '优惠券核销时间（UTC）',
    version BIGINT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    PRIMARY KEY (id),
    KEY idx_tenant_id (tenant_id),
    UNIQUE KEY uk_coupon_no (coupon_no),
    KEY idx_member_status (member_id, coupon_status),
    KEY idx_template (coupon_template_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci COMMENT='会员优惠券';

-- Table: ht_coupon_receive_record
CREATE TABLE ht_coupon_receive_record (
    id BIGINT NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
    tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户数据隔离',
    coupon_template_id BIGINT NOT NULL COMMENT '关联优惠券模板主键ID',
    member_id BIGINT NOT NULL COMMENT '关联会员主键ID',
    member_coupon_id BIGINT NOT NULL COMMENT '关联会员优惠券实例ID',
    receive_status VARCHAR(20) NOT NULL COMMENT '优惠券领取处理状态',
    idempotency_key VARCHAR(128) NOT NULL COMMENT '优惠券领取请求幂等键，防止重复领取',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    PRIMARY KEY (id),
    KEY idx_tenant_id (tenant_id),
    UNIQUE KEY uk_receive_idempotency (idempotency_key),
    KEY idx_member_template (member_id, coupon_template_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci COMMENT='优惠券领取记录';

-- Table: ht_coupon_use_record
CREATE TABLE ht_coupon_use_record (
    id BIGINT NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
    tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户数据隔离',
    member_coupon_id BIGINT NOT NULL COMMENT '关联会员优惠券实例ID',
    order_id BIGINT NOT NULL COMMENT '关联订单主键ID',
    order_no VARCHAR(64) NOT NULL COMMENT '订单编号',
    discount_amount DECIMAL(12,2) NOT NULL COMMENT '本次核销实际抵扣金额',
    use_status VARCHAR(20) NOT NULL COMMENT '优惠券核销记录状态',
    use_time DATETIME(3) COMMENT '优惠券核销时间（UTC）',
    cancel_time DATETIME(3) COMMENT '优惠券核销撤销时间（UTC）',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    PRIMARY KEY (id),
    KEY idx_tenant_id (tenant_id),
    UNIQUE KEY uk_coupon_order (member_coupon_id, order_id),
    KEY idx_order (order_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci COMMENT='优惠券使用记录';

-- Table: ht_order_discount_allocation
CREATE TABLE ht_order_discount_allocation (
    id BIGINT NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
    tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户数据隔离',
    order_id BIGINT NOT NULL COMMENT '关联订单主键ID',
    order_item_id BIGINT NOT NULL COMMENT '关联订单房型明细主键ID',
    discount_type VARCHAR(24) NOT NULL COMMENT '优惠来源类型，例如平台优惠、商户优惠、会员等级优惠或优惠券',
    coupon_id BIGINT COMMENT '关联优惠券实例或优惠券来源ID；非券类优惠可为空',
    allocation_base_amount DECIMAL(12,2) NOT NULL COMMENT '计算该优惠分摊比例时采用的明细优惠前金额',
    allocation_ratio DECIMAL(12,8) NOT NULL COMMENT '该订单明细承担订单级优惠的比例',
    discount_amount DECIMAL(12,2) NOT NULL COMMENT '分配至该订单明细的优惠金额',
    rounding_adjustment DECIMAL(12,2) NOT NULL DEFAULT 0 COMMENT '比例分摊时分配至本明细的舍入尾差金额',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    PRIMARY KEY (id),
    KEY idx_tenant_id (tenant_id),
    KEY idx_order (order_id),
    KEY idx_order_item (order_item_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci COMMENT='订单优惠分摊';

-- Table: ht_event_outbox（hotel_member本地Outbox实例）
CREATE TABLE ht_event_outbox (
    id BIGINT NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
    tenant_id BIGINT COMMENT '租户ID；平台级事件可为空',
    merchant_id BIGINT COMMENT '商户ID；未关联商户的事件可为空',
    store_id BIGINT COMMENT '门店ID；未关联门店的事件可为空',
    operator_id BIGINT COMMENT '操作人用户ID；系统事件可为空',
    trace_id VARCHAR(128) COMMENT '请求链路追踪ID',
    event_id VARCHAR(128) NOT NULL COMMENT '本地Outbox事件唯一ID，服务内唯一',
    aggregate_type VARCHAR(64) NOT NULL COMMENT '事件聚合根类型，例如ORDER、PAYMENT、INVENTORY',
    aggregate_id VARCHAR(64) NOT NULL COMMENT '事件聚合根业务主键或业务编号',
    event_type VARCHAR(128) NOT NULL COMMENT '事件类型编码',
    payload JSON NOT NULL COMMENT '待发布业务事件完整载荷（JSON），与本地业务事务同库提交',
    publish_status VARCHAR(24) NOT NULL DEFAULT 'PENDING' COMMENT '事件发布状态：PENDING-待发布及重试；SUCCESS-已发布',
    retry_count INT NOT NULL DEFAULT 0 COMMENT '已重试次数',
    next_retry_time DATETIME(3) COMMENT '下次重试时间（UTC）',
    publish_time DATETIME(3) COMMENT '事件发布时间（UTC）',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    PRIMARY KEY (id),
    UNIQUE KEY uk_event_id (event_id),
    KEY idx_publish (publish_status, next_retry_time),
    KEY idx_tenant_create (tenant_id, create_time),
    KEY idx_aggregate (aggregate_type, aggregate_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='业务事件Outbox';

-- ============================================================
-- Schema: hotel_message
-- ============================================================
USE `hotel_message`;

-- Table: ht_message_template
CREATE TABLE ht_message_template (
    id BIGINT NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
    tenant_id BIGINT NOT NULL DEFAULT 0 COMMENT '所属租户ID；0表示平台共享消息模板',
    template_code VARCHAR(64) NOT NULL COMMENT '消息模板编码',
    template_name VARCHAR(128) NOT NULL COMMENT '模板名称',
    channel VARCHAR(24) NOT NULL COMMENT '消息发送渠道',
    content TEXT NOT NULL COMMENT '消息模板正文',
    template_status TINYINT NOT NULL DEFAULT 1 COMMENT '消息模板状态',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    update_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
        ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '最后更新时间（UTC）',
    PRIMARY KEY (id),
    KEY idx_tenant_id (tenant_id),
    UNIQUE KEY uk_tenant_template_code_channel (tenant_id, template_code, channel)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci COMMENT='消息模板';

-- Table: ht_message_send_record
CREATE TABLE ht_message_send_record (
    id BIGINT NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
    tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户数据隔离',
    message_no VARCHAR(64) NOT NULL COMMENT '消息发送业务编号',
    template_code VARCHAR(64) COMMENT '消息模板编码',
    channel VARCHAR(24) NOT NULL COMMENT '消息发送渠道',
    receiver VARCHAR(128) NOT NULL COMMENT '消息接收方标识，例如用户ID、手机号或OpenID',
    business_type VARCHAR(24) COMMENT '关联业务类型',
    business_no VARCHAR(64) COMMENT '关联业务编号',
    send_status VARCHAR(24) NOT NULL COMMENT '消息发送处理状态',
    provider_message_id VARCHAR(128) COMMENT '第三方消息服务商消息ID',
    fail_reason VARCHAR(1000) COMMENT '消息发送失败原因',
    send_time DATETIME(3) COMMENT '消息发送时间（UTC）',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    PRIMARY KEY (id),
    KEY idx_tenant_id (tenant_id),
    UNIQUE KEY uk_message_no (message_no),
    KEY idx_business (business_type, business_no),
    KEY idx_status_time (send_status, create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci COMMENT='消息发送记录';

-- Table: ht_message_subscription
CREATE TABLE ht_message_subscription (
    id BIGINT NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
    tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户数据隔离',
    member_id BIGINT NOT NULL COMMENT '订阅消息的会员ID',
    template_code VARCHAR(64) NOT NULL COMMENT '订阅的消息模板编码',
    channel VARCHAR(24) NOT NULL COMMENT '订阅对应的消息渠道',
    subscription_status VARCHAR(20) NOT NULL COMMENT '消息订阅状态',
    update_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
        ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '最后更新时间（UTC）',
    PRIMARY KEY (id),
    KEY idx_tenant_id (tenant_id),
    UNIQUE KEY uk_member_template_channel (member_id, template_code, channel)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci COMMENT='消息订阅';

-- Table: ht_message_consume_record
CREATE TABLE ht_message_consume_record (
    id BIGINT NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
    tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户数据隔离',
    consumer_name VARCHAR(128) NOT NULL COMMENT '消息消费者名称',
    event_id VARCHAR(128) NOT NULL COMMENT '被消费的业务事件唯一ID',
    consume_status VARCHAR(24) NOT NULL COMMENT '消息消费处理状态',
    retry_count INT NOT NULL DEFAULT 0 COMMENT '已重试次数',
    last_error VARCHAR(1000) COMMENT '最近一次错误信息',
    consumed_time DATETIME(3) COMMENT '消息消费完成时间（UTC）',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    PRIMARY KEY (id),
    KEY idx_tenant_id (tenant_id),
    UNIQUE KEY uk_consumer_event (consumer_name, event_id),
    KEY idx_status_time (consume_status, create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci COMMENT='消息消费幂等记录';

-- Table: ht_message_task
CREATE TABLE ht_message_task (
    id BIGINT NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
    tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户数据隔离',
    task_no VARCHAR(64) NOT NULL COMMENT '任务业务编号',
    task_type VARCHAR(32) NOT NULL COMMENT '任务类型',
    business_no VARCHAR(64) NOT NULL COMMENT '关联业务编号',
    task_status VARCHAR(24) NOT NULL COMMENT '任务处理状态',
    retry_count INT NOT NULL DEFAULT 0 COMMENT '已重试次数',
    next_retry_time DATETIME(3) COMMENT '下次重试时间（UTC）',
    last_error VARCHAR(1000) COMMENT '最近一次错误信息',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    update_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
        ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '最后更新时间（UTC）',
    PRIMARY KEY (id),
    KEY idx_tenant_id (tenant_id),
    UNIQUE KEY uk_task_no (task_no),
    KEY idx_retry (task_status, next_retry_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci COMMENT='消息任务';

-- Table: ht_event_outbox（hotel_message本地Outbox实例）
CREATE TABLE ht_event_outbox (
    id BIGINT NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
    tenant_id BIGINT COMMENT '租户ID；平台级事件可为空',
    merchant_id BIGINT COMMENT '商户ID；未关联商户的事件可为空',
    store_id BIGINT COMMENT '门店ID；未关联门店的事件可为空',
    operator_id BIGINT COMMENT '操作人用户ID；系统事件可为空',
    trace_id VARCHAR(128) COMMENT '请求链路追踪ID',
    event_id VARCHAR(128) NOT NULL COMMENT '本地Outbox事件唯一ID，服务内唯一',
    aggregate_type VARCHAR(64) NOT NULL COMMENT '事件聚合根类型，例如ORDER、PAYMENT、INVENTORY',
    aggregate_id VARCHAR(64) NOT NULL COMMENT '事件聚合根业务主键或业务编号',
    event_type VARCHAR(128) NOT NULL COMMENT '事件类型编码',
    payload JSON NOT NULL COMMENT '待发布业务事件完整载荷（JSON），与本地业务事务同库提交',
    publish_status VARCHAR(24) NOT NULL DEFAULT 'PENDING' COMMENT '事件发布状态：PENDING-待发布及重试；SUCCESS-已发布',
    retry_count INT NOT NULL DEFAULT 0 COMMENT '已重试次数',
    next_retry_time DATETIME(3) COMMENT '下次重试时间（UTC）',
    publish_time DATETIME(3) COMMENT '事件发布时间（UTC）',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    PRIMARY KEY (id),
    UNIQUE KEY uk_event_id (event_id),
    KEY idx_publish (publish_status, next_retry_time),
    KEY idx_tenant_create (tenant_id, create_time),
    KEY idx_aggregate (aggregate_type, aggregate_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='业务事件Outbox';

-- ============================================================
-- Schema: hotel_ops
-- ============================================================
USE `hotel_ops`;

-- Table: ht_business_audit_log
CREATE TABLE ht_business_audit_log (
    id BIGINT NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
    tenant_id BIGINT COMMENT '所属租户ID，用于租户数据隔离；认证前/平台级事件可为空，原因写入 detail_json',
    merchant_id BIGINT COMMENT '所属商户ID，用于商户数据隔离',
    store_id BIGINT COMMENT '所属门店ID，用于门店维度查询和权限校验',
    operator_id BIGINT COMMENT '操作人用户ID',
    operator_type VARCHAR(24) NOT NULL COMMENT '操作人类型',
    business_type VARCHAR(64) NOT NULL COMMENT '关联业务类型',
    business_id VARCHAR(64) COMMENT '业务对象ID或业务编号',
    action VARCHAR(64) NOT NULL COMMENT '执行的业务动作',
    request_id VARCHAR(128) COMMENT '请求链路追踪ID',
    result_status VARCHAR(24) NOT NULL COMMENT '操作执行结果状态',
    detail_json JSON COMMENT '审计事件详情及必要变更快照（JSON）',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    PRIMARY KEY (id),
    KEY idx_tenant_id (tenant_id),
    KEY idx_business (business_type, business_id),
    KEY idx_operator_time (operator_id, create_time),
    KEY idx_store_time (store_id, create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci COMMENT='业务审计日志';

-- Table: ht_business_task
CREATE TABLE ht_business_task (
    id BIGINT NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
    tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户数据隔离',
    task_no VARCHAR(64) NOT NULL COMMENT '任务业务编号',
    task_type VARCHAR(64) NOT NULL COMMENT '任务类型',
    business_no VARCHAR(64) COMMENT '关联业务编号',
    task_status VARCHAR(24) NOT NULL COMMENT '任务处理状态',
    retry_count INT NOT NULL DEFAULT 0 COMMENT '已重试次数',
    next_retry_time DATETIME(3) COMMENT '下次重试时间（UTC）',
    last_error VARCHAR(1000) COMMENT '最近一次错误信息',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    update_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3)
        ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '最后更新时间（UTC）',
    PRIMARY KEY (id),
    KEY idx_tenant_id (tenant_id),
    UNIQUE KEY uk_task_no (task_no),
    KEY idx_task_retry (task_status, next_retry_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci COMMENT='业务任务';

-- Table: ht_data_export_record
CREATE TABLE ht_data_export_record (
    id BIGINT NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
    tenant_id BIGINT NOT NULL COMMENT '所属租户ID，用于租户数据隔离',
    export_no VARCHAR(64) NOT NULL COMMENT '数据导出业务编号',
    operator_id BIGINT NOT NULL COMMENT '操作人用户ID',
    export_type VARCHAR(64) NOT NULL COMMENT '导出数据类型',
    filter_snapshot JSON COMMENT '创建导出任务时的筛选条件快照（JSON）',
    file_path VARCHAR(500) COMMENT '导出文件存储路径',
    export_status VARCHAR(24) NOT NULL COMMENT '导出任务状态',
    expire_time DATETIME(3) COMMENT '导出文件下载链接或文件数据的失效时间（UTC）',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    PRIMARY KEY (id),
    KEY idx_tenant_id (tenant_id),
    UNIQUE KEY uk_export_no (export_no),
    KEY idx_operator_time (operator_id, create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci COMMENT='数据导出记录';

-- Table: ht_event_outbox（hotel_ops本地Outbox实例）
CREATE TABLE ht_event_outbox (
    id BIGINT NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
    tenant_id BIGINT COMMENT '租户ID；平台级事件可为空',
    merchant_id BIGINT COMMENT '商户ID；未关联商户的事件可为空',
    store_id BIGINT COMMENT '门店ID；未关联门店的事件可为空',
    operator_id BIGINT COMMENT '操作人用户ID；系统事件可为空',
    trace_id VARCHAR(128) COMMENT '请求链路追踪ID',
    event_id VARCHAR(128) NOT NULL COMMENT '本地Outbox事件唯一ID，服务内唯一',
    aggregate_type VARCHAR(64) NOT NULL COMMENT '事件聚合根类型，例如ORDER、PAYMENT、INVENTORY',
    aggregate_id VARCHAR(64) NOT NULL COMMENT '事件聚合根业务主键或业务编号',
    event_type VARCHAR(128) NOT NULL COMMENT '事件类型编码',
    payload JSON NOT NULL COMMENT '待发布业务事件完整载荷（JSON），与本地业务事务同库提交',
    publish_status VARCHAR(24) NOT NULL DEFAULT 'PENDING' COMMENT '事件发布状态：PENDING-待发布及重试；SUCCESS-已发布',
    retry_count INT NOT NULL DEFAULT 0 COMMENT '已重试次数',
    next_retry_time DATETIME(3) COMMENT '下次重试时间（UTC）',
    publish_time DATETIME(3) COMMENT '事件发布时间（UTC）',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
    PRIMARY KEY (id),
    UNIQUE KEY uk_event_id (event_id),
    KEY idx_publish (publish_status, next_retry_time),
    KEY idx_tenant_create (tenant_id, create_time),
    KEY idx_aggregate (aggregate_type, aggregate_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='业务事件Outbox';

SET FOREIGN_KEY_CHECKS = 1;

-- DB V1.3全量建表结束。
