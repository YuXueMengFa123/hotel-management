-- INIT-03 S3-07：认证前与平台级审计事件没有单一租户，tenant_id 允许为空，原因写入 detail_json。
-- 全新环境由 baseline/init 建表；已存在的本地或测试库执行本迁移。
ALTER TABLE ht_business_audit_log
    MODIFY COLUMN tenant_id BIGINT DEFAULT NULL
    COMMENT '所属租户ID，用于租户数据隔离；认证前/平台级事件可为空，原因写入 detail_json';
