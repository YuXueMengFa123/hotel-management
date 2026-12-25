package com.ruoyi.common.core.tenant;

/**
 * 内部上下文主体类型。
 */
public enum PrincipalType
{
    /** 当前租户下的已认证用户。 */
    USER,
    /** 平台级操作者。 */
    PLATFORM,
    /** 内部服务/后台任务主体。 */
    SERVICE
}
