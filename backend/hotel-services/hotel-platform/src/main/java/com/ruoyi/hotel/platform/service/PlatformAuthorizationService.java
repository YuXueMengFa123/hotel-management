package com.ruoyi.hotel.platform.service;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.common.core.constant.HttpStatus;
import com.ruoyi.common.core.exception.ServiceException;
import com.ruoyi.common.redis.service.TenantAuthzVersionService;
import com.ruoyi.hotel.platform.repository.PlatformMembershipRepository;
import com.ruoyi.hotel.platform.repository.PlatformOutboxRepository;

/**
 * 平台侧的租户授权状态变更。状态写库、授权版本递增和本地 Outbox 写在同一操作中；
 * 版本键缺失时失败关闭，不产生“数据库已改但旧 Token 仍有效”的结果。
 */
@Service
public class PlatformAuthorizationService
{
    public static final String TENANT_STATUS_CHANGED = "TENANT_STATUS_CHANGED";
    public static final String MEMBERSHIP_STATUS_CHANGED = "MEMBERSHIP_STATUS_CHANGED";
    public static final String MEMBERSHIP_ROLE_REVOKED = "MEMBERSHIP_ROLE_REVOKED";
    public static final String SOURCE_SERVICE = "hotel-platform";
    public static final int EVENT_VERSION = 1;

    private final PlatformMembershipRepository membershipRepository;
    private final PlatformOutboxRepository outboxRepository;
    private final TenantAuthzVersionService versionService;
    private final ObjectMapper objectMapper;

    public PlatformAuthorizationService(PlatformMembershipRepository membershipRepository,
            PlatformOutboxRepository outboxRepository, TenantAuthzVersionService versionService,
            ObjectMapper objectMapper)
    {
        this.membershipRepository = membershipRepository;
        this.outboxRepository = outboxRepository;
        this.versionService = versionService;
        this.objectMapper = objectMapper;
    }

    @Transactional(rollbackFor = Exception.class)
    public String updateTenantStatus(Long tenantId, String status, String traceId, Long operatorId)
    {
        requireId(tenantId, "tenantId");
        requireStatus(status);
        if (membershipRepository.updateTenantStatus(tenantId, status) != 1)
        {
            throw new ServiceException("租户不存在", HttpStatus.NOT_FOUND);
        }
        long tenantVersion = versionService.incrementTenantVersion(tenantId);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("tenantId", tenantId);
        data.put("status", status);
        data.put("tenantVersion", tenantVersion);
        return appendOutbox(tenantId, TENANT_STATUS_CHANGED, "TENANT", String.valueOf(tenantId), traceId,
                operatorId, data);
    }

    @Transactional(rollbackFor = Exception.class)
    public String updateMembershipStatus(Long tenantId, Long membershipId, String status, String traceId,
            Long operatorId)
    {
        requireId(tenantId, "tenantId");
        requireId(membershipId, "membershipId");
        requireStatus(status);
        if (membershipRepository.updateMembershipStatus(tenantId, membershipId, status) != 1)
        {
            throw new ServiceException("成员关系不存在", HttpStatus.NOT_FOUND);
        }
        long membershipVersion = versionService.incrementMembershipVersion(tenantId, membershipId);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("tenantId", tenantId);
        data.put("membershipId", membershipId);
        data.put("status", status);
        data.put("membershipVersion", membershipVersion);
        return appendOutbox(tenantId, MEMBERSHIP_STATUS_CHANGED, "MEMBERSHIP", String.valueOf(membershipId),
                traceId, operatorId, data);
    }

    @Transactional(rollbackFor = Exception.class)
    public String revokeMembershipRole(Long tenantId, Long membershipId, Long roleId, String traceId,
            Long operatorId)
    {
        requireId(tenantId, "tenantId");
        requireId(membershipId, "membershipId");
        requireId(roleId, "roleId");
        if (membershipRepository.revokeMembershipRole(tenantId, membershipId, roleId) != 1)
        {
            throw new ServiceException("成员角色关联不存在", HttpStatus.NOT_FOUND);
        }
        long membershipVersion = versionService.incrementMembershipVersion(tenantId, membershipId);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("tenantId", tenantId);
        data.put("membershipId", membershipId);
        data.put("roleId", roleId);
        data.put("membershipVersion", membershipVersion);
        return appendOutbox(tenantId, MEMBERSHIP_ROLE_REVOKED, "MEMBERSHIP", String.valueOf(membershipId),
                traceId, operatorId, data);
    }

    private String appendOutbox(Long tenantId, String eventType, String aggregateType, String aggregateId,
            String traceId, Long operatorId, Map<String, Object> data)
    {
        String eventId = UUID.randomUUID().toString();
        String resolvedTraceId = traceId == null || traceId.isBlank() ? "event-" + eventId : traceId;
        Instant occurredAt = Instant.now();
        Map<String, Object> envelope = new LinkedHashMap<>();
        envelope.put("eventVersion", EVENT_VERSION);
        envelope.put("occurredAt", occurredAt.toString());
        envelope.put("sourceService", SOURCE_SERVICE);
        envelope.put("data", data);
        String payload;
        try
        {
            payload = objectMapper.writeValueAsString(envelope);
        }
        catch (JsonProcessingException e)
        {
            throw new IllegalStateException("Failed to serialize outbox event", e);
        }
        long outboxId = UUID.randomUUID().getMostSignificantBits() & Long.MAX_VALUE;
        outboxRepository.insert(outboxId, tenantId, operatorId, resolvedTraceId, eventId, aggregateType,
                aggregateId, eventType, payload, occurredAt);
        return eventId;
    }

    private static void requireStatus(String status)
    {
        if (!"ACTIVE".equals(status) && !"DISABLED".equals(status))
        {
            throw new ServiceException("状态只允许 ACTIVE 或 DISABLED", HttpStatus.BAD_REQUEST);
        }
    }

    private static void requireId(Long id, String name)
    {
        if (id == null || id <= 0)
        {
            throw new ServiceException(name + " must be positive", HttpStatus.BAD_REQUEST);
        }
    }
}
