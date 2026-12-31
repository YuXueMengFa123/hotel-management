-- INIT-05 DB V1.4 / P1 添加列与生成列
-- 依据：docs/engineering/INIT-05/G1-09-缺口问题单与DB增量变更单.md §2.1、§2.2 P1
-- 前置：P0 结果必须为 P0_PASS；不得在存在阻断项时执行本脚本。
-- 说明：本阶段只新增可空/有默认的列与生成列，不添加 V1.4 唯一键；不修改既有 V1.3 基线文件。
SET NAMES utf8mb4;

-- hotel_platform：平台配置、城市、租户、成员、角色
ALTER TABLE hotel_platform.ht_platform_config
    ADD COLUMN version BIGINT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号';

ALTER TABLE hotel_platform.ht_city
    ADD COLUMN version BIGINT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号';

ALTER TABLE hotel_platform.ht_tenant
    MODIFY COLUMN init_status VARCHAR(20) NOT NULL DEFAULT 'PENDING'
        COMMENT '初始化状态：NOT_APPLICABLE/PENDING/PROCESSING/SUCCESS/FAILED',
    ADD COLUMN init_request_key VARCHAR(64) NULL COMMENT '初始化幂等请求键',
    ADD COLUMN init_request_hash CHAR(64) NULL COMMENT '初始化请求指纹SHA-256',
    ADD COLUMN init_attempt_count INT NOT NULL DEFAULT 0 COMMENT '人工重试次数',
    ADD COLUMN init_last_attempt_time DATETIME(3) NULL COMMENT '最近初始化/重试时间（UTC）',
    ADD COLUMN init_error_code VARCHAR(64) NULL COMMENT '初始化失败错误码',
    ADD COLUMN init_error_message VARCHAR(500) NULL COMMENT '初始化失败安全文案';

ALTER TABLE hotel_platform.ht_tenant_membership
    MODIFY COLUMN membership_status VARCHAR(20) NOT NULL DEFAULT 'INVITED'
        COMMENT '成员状态：INVITED/ACTIVE/DISABLED/QUIT/CLOSED',
    ADD COLUMN employee_no VARCHAR(32) NULL COMMENT '员工编号',
    ADD COLUMN employee_name VARCHAR(64) NULL COMMENT '员工姓名',
    ADD COLUMN expire_time DATETIME(3) NULL COMMENT '成员到期时间（UTC）',
    ADD COLUMN version BIGINT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    ADD COLUMN owner_guard BIGINT GENERATED ALWAYS AS (CASE WHEN is_owner = 1 THEN tenant_id ELSE NULL END) STORED
        COMMENT 'owner唯一保护列';

ALTER TABLE hotel_platform.ht_tenant_role
    ADD COLUMN remark VARCHAR(500) NULL COMMENT '角色说明',
    ADD COLUMN version BIGINT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号';

-- hotel_merchant：商户、门店（不修改 ht_store_business_config、ht_merchant_user、ht_store_user）
ALTER TABLE hotel_merchant.ht_merchant
    ADD COLUMN city_code VARCHAR(20) NULL COMMENT '所在城市编码',
    ADD COLUMN address VARCHAR(255) NULL COMMENT '地址',
    ADD COLUMN is_default TINYINT NOT NULL DEFAULT 0 COMMENT '是否默认商户：0否1是',
    ADD COLUMN request_key VARCHAR(64) NULL COMMENT '创建幂等请求键',
    ADD COLUMN request_hash CHAR(64) NULL COMMENT '创建请求指纹SHA-256',
    ADD COLUMN version BIGINT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    ADD COLUMN default_guard TINYINT GENERATED ALWAYS AS (CASE WHEN is_default = 1 THEN 1 ELSE NULL END) STORED
        COMMENT '默认商户唯一保护列';

ALTER TABLE hotel_merchant.ht_store
    ADD COLUMN store_type VARCHAR(32) NOT NULL DEFAULT 'STANDARD' COMMENT '门店类型：STANDARD/FLAGSHIP/BUDGET',
    ADD COLUMN contact_name VARCHAR(64) NULL COMMENT '联系人',
    ADD COLUMN contact_phone VARCHAR(32) NULL COMMENT '联系电话',
    ADD COLUMN remark VARCHAR(500) NULL COMMENT '备注',
    ADD COLUMN request_key VARCHAR(64) NULL COMMENT '创建幂等请求键',
    ADD COLUMN request_hash CHAR(64) NULL COMMENT '创建请求指纹SHA-256',
    ADD COLUMN version BIGINT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号';

-- P1 完成后由迁移执行人核对 information_schema：新增列 29 个、既有约束不变，再进入 P2。
SELECT 'P1_DONE' AS p1_result, 29 AS expected_new_columns;
