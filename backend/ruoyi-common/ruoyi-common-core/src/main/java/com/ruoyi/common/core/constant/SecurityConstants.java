package com.ruoyi.common.core.constant;

/**
 * 权限相关通用常量
 * 
 * @author ruoyi
 */
public class SecurityConstants
{
    /**
     * 用户ID字段
     */
    public static final String DETAILS_USER_ID = "user_id";

    /**
     * 用户名字段
     */
    public static final String DETAILS_USERNAME = "username";

    /**
     * 授权信息字段
     */
    public static final String AUTHORIZATION_HEADER = "Authorization";

    /**
     * 请求来源
     */
    public static final String FROM_SOURCE = "from-source";

    /**
     * 内部请求
     */
    public static final String INNER = "inner";

    /**
     * 用户标识
     */
    public static final String USER_KEY = "user_key";

    /**
     * 登录用户
     */
    public static final String LOGIN_USER = "login_user";

    /**
     * 角色权限
     */
    public static final String ROLE_PERMISSION = "role_permission";

    /**
     * 当前租户ID
     */
    public static final String TENANT_ID = "tenant_id";

    /**
     * 当前租户成员关系ID
     */
    public static final String MEMBERSHIP_ID = "membership_id";

    /**
     * 租户上下文版本
     */
    public static final String TENANT_VERSION = "tenant_ver";

    /**
     * 成员关系上下文版本
     */
    public static final String MEMBERSHIP_VERSION = "membership_ver";

    /**
     * 内部租户上下文头
     */
    public static final String HOTEL_CONTEXT = "X-Hotel-Context";

    /**
     * 平台级跨租户只读权限
     */
    public static final String PLATFORM_CROSS_TENANT_PERMISSION = "hotel:platform:cross-tenant";
}
