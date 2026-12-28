package com.ruoyi.common.core.tenant;

import java.util.Set;

/**
 * 租户数据隔离表目录。租户业务表来自 DB V1.3 的 65 张带 tenant_id 业务表，
 * 并补充 4 张带 tenant_id 的租户模型表；全局表为 3 张无 tenant_id 的配置表。
 * 模型表共 5 张，其中 ht_tenant 自身没有 tenant_id，不进入通用守卫；
 * 各 schema 的 ht_event_outbox 同样由平台内部受控路径访问。
 * ht_message_template 的 tenant_id=0 为共享模板，查询允许显式的
 * (tenant_id = ? OR tenant_id = 0) 条件，写入仍必须绑定当前租户。
 */
public final class TenantTableCatalog
{
    private static final Set<String> TENANT_BUSINESS_TABLES = Set.of(
            "ht_account_ledger", "ht_business_audit_log", "ht_business_task", "ht_callback_record",
            "ht_commission_detail", "ht_commission_rule", "ht_coupon_receive_record", "ht_coupon_template",
            "ht_coupon_use_record", "ht_data_export_record", "ht_guest", "ht_hourly_package",
            "ht_hourly_price_rule", "ht_inventory_change_log", "ht_inventory_lock", "ht_inventory_lock_item",
            "ht_inventory_reconcile_record", "ht_long_rent_bill", "ht_long_rent_bill_detail", "ht_long_rent_order",
            "ht_long_rent_plan", "ht_long_rent_renewal", "ht_long_rent_termination", "ht_member",
            "ht_member_coupon", "ht_member_level", "ht_member_level_rule", "ht_merchant", "ht_merchant_account",
            "ht_merchant_user", "ht_message_consume_record", "ht_message_send_record", "ht_message_subscription",
            "ht_message_task", "ht_message_template", "ht_order", "ht_order_cancel", "ht_order_checkin",
            "ht_order_checkout", "ht_order_discount_allocation", "ht_order_item", "ht_order_room",
            "ht_order_room_change", "ht_order_room_guest", "ht_order_status_log", "ht_payment_order",
            "ht_payment_transaction", "ht_physical_room", "ht_refund_order", "ht_room_image",
            "ht_room_occupancy", "ht_room_price_rule", "ht_room_resource_lock", "ht_room_type",
            "ht_room_type_day_inventory", "ht_room_type_facility", "ht_room_type_sale_config",
            "ht_room_type_time_inventory", "ht_settlement_detail", "ht_settlement_order", "ht_store",
            "ht_store_business_config", "ht_store_user", "ht_trade_reconcile_record", "ht_withdrawal_order");

    private static final Set<String> TENANT_MODEL_TABLES = Set.of(
            "ht_tenant", "ht_tenant_membership", "ht_tenant_role", "ht_tenant_role_permission",
            "ht_tenant_membership_role");

    private static final Set<String> GLOBAL_TABLES = Set.of(
            "ht_platform_config", "ht_city", "ht_room_facility");

    private static final Set<String> TENANT_TABLES = java.util.stream.Stream.concat(
            TENANT_BUSINESS_TABLES.stream(),
            TENANT_MODEL_TABLES.stream().filter(table -> !"ht_tenant".equals(table)))
            .collect(java.util.stream.Collectors.toUnmodifiableSet());

    private TenantTableCatalog()
    {
    }

    public static Set<String> tenantBusinessTables()
    {
        return TENANT_BUSINESS_TABLES;
    }

    public static Set<String> tenantTables()
    {
        return TENANT_TABLES;
    }

    public static Set<String> globalTables()
    {
        return GLOBAL_TABLES;
    }

    public static Set<String> tenantModelTables()
    {
        return TENANT_MODEL_TABLES;
    }

    public static boolean isSharedTemplateTable(String table)
    {
        return "ht_message_template".equals(normalize(table));
    }

    public static boolean isTenantTable(String table)
    {
        return TENANT_TABLES.contains(normalize(table));
    }

    public static boolean isGlobalTable(String table)
    {
        return GLOBAL_TABLES.contains(normalize(table));
    }

    public static String normalize(String table)
    {
        if (table == null)
        {
            return "";
        }
        String value = table.trim().replace("`", "").replace("\"", "");
        int dot = value.lastIndexOf('.');
        if (dot >= 0)
        {
            value = value.substring(dot + 1);
        }
        return value.toLowerCase(java.util.Locale.ROOT);
    }
}
