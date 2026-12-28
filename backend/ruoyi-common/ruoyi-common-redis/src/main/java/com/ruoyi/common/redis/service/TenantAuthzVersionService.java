package com.ruoyi.common.redis.service;

import java.util.List;
import java.util.Objects;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;
import com.ruoyi.common.core.tenant.TenantAuthzVersionKeys;

/**
 * 租户/成员关系授权版本读写。键缺失返回 null，由调用方失败关闭；版本单调递增。
 */
@Component
public class TenantAuthzVersionService
{
    private static final String INCREMENT_IF_EXISTS =
            "if redis.call('exists', KEYS[1]) == 0 then return -1 end return redis.call('incr', KEYS[1])";

    private static final DefaultRedisScript<Long> INCREMENT_SCRIPT =
            new DefaultRedisScript<>(INCREMENT_IF_EXISTS, Long.class);

    private final StringRedisTemplate stringRedisTemplate;

    public TenantAuthzVersionService(StringRedisTemplate stringRedisTemplate)
    {
        this.stringRedisTemplate = Objects.requireNonNull(stringRedisTemplate, "stringRedisTemplate");
    }

    public Long getTenantVersion(Long tenantId)
    {
        return read(TenantAuthzVersionKeys.tenantVersionKey(tenantId));
    }

    public Long getMembershipVersion(Long tenantId, Long membershipId)
    {
        return read(TenantAuthzVersionKeys.membershipVersionKey(tenantId, membershipId));
    }

    public void initializeTenantVersion(Long tenantId)
    {
        stringRedisTemplate.opsForValue().setIfAbsent(TenantAuthzVersionKeys.tenantVersionKey(tenantId), "1");
    }

    public void initializeMembershipVersion(Long tenantId, Long membershipId)
    {
        stringRedisTemplate.opsForValue()
                .setIfAbsent(TenantAuthzVersionKeys.membershipVersionKey(tenantId, membershipId), "1");
    }

    public long incrementTenantVersion(Long tenantId)
    {
        return increment(TenantAuthzVersionKeys.tenantVersionKey(tenantId));
    }

    public long incrementMembershipVersion(Long tenantId, Long membershipId)
    {
        return increment(TenantAuthzVersionKeys.membershipVersionKey(tenantId, membershipId));
    }

    private Long read(String key)
    {
        String value = stringRedisTemplate.opsForValue().get(key);
        if (value == null || value.isBlank())
        {
            return null;
        }
        try
        {
            return Long.parseLong(value);
        }
        catch (NumberFormatException e)
        {
            throw new IllegalStateException("Invalid tenant authz version for key " + key, e);
        }
    }

    private long increment(String key)
    {
        Long value = stringRedisTemplate.execute(INCREMENT_SCRIPT, List.of(key));
        if (value == null || value < 0)
        {
            throw new IllegalStateException("Tenant authz version key is missing for " + key);
        }
        return value;
    }
}
