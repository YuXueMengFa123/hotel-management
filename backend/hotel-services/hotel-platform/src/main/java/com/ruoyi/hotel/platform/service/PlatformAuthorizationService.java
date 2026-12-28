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
 * 平台侧的租户授权状态变更。状态写库、授权版本递增、本地 Outbox 与审计写在同一操作中；
 * 版本键缺失或审计失败时失败关闭，不产生“数据库已改但旧 Token 仍有效”的结果。
 */
@Service
public class PlatformAuthorizationService
{
    public static final String TENANT_STATUS_CHANGED = "TENANT_STATUS_CHANGED";
    public static final String MEMBERSHIP_STATUS_CHANGED = "MEMBERSHIP_STATUS_CHANGED";
    public static final String MEMBERSHIP_ROLE_REVOKED = "MEMBERSHIP_ROLE_REVOKED";
    public static final String MEMBERSHIP_ROLE_GRANTED = "MEMBERSHIP_ROLE_GRANTED";
    public static final String SOURCE_SERVICE = "hotel-platform";
    public static final int EVENT_VERSION = 1;

    private final PlatformMembershipRepository membershipRepository;
    private final PlatformOutboxRepository outboxRepository;
    private final TenantAuthzVersionService versionService;
    private final ObjectMapper objectMapper;
    private final PlatformAuditService auditService;

    public PlatformAuthorizationService(PlatformMembershipRepository membershipRepository,
            PlatformOutboxRepository outboxRepository, TenantAuthzVersionService versionService,
            ObjectMapper objectMapper, PlatformAuditService auditService)
    {
        this.membershipRepository = membershipRepository;
        this.outboxRepository = outboxRepository;
        this.versionService = versionService;
        this.objectMapper = objectMapper;
        this.auditService = auditService;
    }

    @Transactional(rollbackFor = Exception.class)
    public String updateTenantStatus(Long tenantId, String status, String traceId, Long operatorId)
    {
        requireId(tenantId, "tenantId");
        requireStatus(status);
        String resolvedTraceId = resolveTraceId(traceId);
        String previousStatus = membershipRepository.findTenantStatus(tenantId);
        if (membershipRepository.updateTenantStatus(tenantId, status) != 1)
        {
            auditFailure(tenantId, operatorId, TENANT_STATUS_CHANGED, "STATUS_CHANGE",
                    String.valueOf(tenantId), resolvedTraceId, "租户不存在");
            throw new ServiceException("租户不存在", HttpStatus.NOT_FOUND);
        }
        long tenantVersion = versionService.incrementTenantVersion(tenantId);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("tenantId", tenantId);
        data.put("previousStatus", previousStatus);
        data.put("status", status);
        data.put("tenantVersion", tenantVersion);
        String eventId = appendOutbox(tenantId, TENANT_STATUS_CHANGED, "TENANT", String.valueOf(tenantId),
                resolvedTraceId, operatorId, data);
        Map<String, Object> detail = new LinkedHashMap<>(data);
        detail.put("eventId", eventId);
        auditSuccess(tenantId, operatorId, TENANT_STATUS_CHANGED, "STATUS_CHANGE", String.valueOf(tenantId),
                resolvedTraceId, detail);
        return eventId;
    }

    @Transactional(rollbackFor = Exception.class)
    public String updateMembershipStatus(Long tenantId, Long membershipId, String status, String traceId,
            Long operatorId)
    {
        requireId(tenantId, "tenantId");
        requireId(membershipId, "membershipId");
        requireStatus(status);
        String resolvedTraceId = resolveTraceId(traceId);
        String previousStatus = membershipRepository.findMembershipStatus(tenantId, membershipId);
        if (membershipRepository.updateMembershipStatus(tenantId, membershipId, status) != 1)
        {
            auditFailure(tenantId, operatorId, MEMBERSHIP_STATUS_CHANGED, "STATUS_CHANGE",
                    String.valueOf(membershipId), resolvedTraceId, "成员关系不存在");
            throw new ServiceException("成员关系不存在", HttpStatus.NOT_FOUND);
        }
        long membershipVersion = versionService.incrementMembershipVersion(tenantId, membershipId);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("tenantId", tenantId);
        data.put("membershipId", membershipId);
        data.put("previousStatus", previousStatus);
        data.put("status", status);
        data.put("membershipVersion", membershipVersion);
        String eventId = appendOutbox(tenantId, MEMBERSHIP_STATUS_CHANGED, "MEMBERSHIP",
                String.valueOf(membershipId), resolvedTraceId, operatorId, data);
        Map<String, Object> detail = new LinkedHashMap<>(data);
        detail.put("eventId", eventId);
        auditSuccess(tenantId, operatorId, MEMBERSHIP_STATUS_CHANGED, "STATUS_CHANGE",
                String.valueOf(membershipId), resolvedTraceId, detail);
        return eventId;
    }

    @Transactional(rollbackFor = Exception.class)
    public String revokeMembershipRole(Long tenantId, Long membershipId, Long roleId, String traceId,
            Long operatorId)
    {
        requireId(tenantId, "tenantId");
        requireId(membershipId, "membershipId");
        requireId(roleId, "roleId");
        String resolvedTraceId = resolveTraceId(traceId);
        if (membershipRepository.revokeMembershipRole(tenantId, membershipId, roleId) != 1)
        {
            auditFailure(tenantId, operatorId, MEMBERSHIP_ROLE_REVOKED, "REVOKE",
                    String.valueOf(membershipId), resolvedTraceId, "成员角色关联不存在");
            throw new ServiceException("成员角色关联不存在", HttpStatus.NOT_FOUND);
        }
        long membershipVersion = versionService.incrementMembershipVersion(tenantId, membershipId);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("tenantId", tenantId);
        data.put("membershipId", membershipId);
        data.put("roleId", roleId);
        data.put("previousGranted", true);
        data.put("granted", false);
        data.put("membershipVersion", membershipVersion);
        String eventId = appendOutbox(tenantId, MEMBERSHIP_ROLE_REVOKED, "MEMBERSHIP",
                String.valueOf(membershipId), resolvedTraceId, operatorId, data);
        Map<String, Object> detail = new LinkedHashMap<>(data);
        detail.put("eventId", eventId);
        auditSuccess(tenantId, operatorId, MEMBERSHIP_ROLE_REVOKED, "REVOKE",
                String.valueOf(membershipId), resolvedTraceId, detail);
        return eventId;
    }

    @Transactional(rollbackFor = Exception.class)
    public String grantMembershipRole(Long tenantId, Long membershipId, Long roleId, String traceId,
            Long operatorId)
    {
        requireId(tenantId, "tenantId");
        requireId(membershipId, "membershipId");
        requireId(roleId, "roleId");
        String resolvedTraceId = resolveTraceId(traceId);
        if (!membershipRepository.membershipExists(tenantId, membershipId))
        {
            auditFailure(tenantId, operatorId, MEMBERSHIP_ROLE_GRANTED, "GRANT",
                    String.valueOf(membershipId), resolvedTraceId, "成员关系不存在");
            throw new ServiceException("成员关系不存在", HttpStatus.NOT_FOUND);
        }
        if (!membershipRepository.activeRoleExists(tenantId, roleId))
        {
            auditFailure(tenantId, operatorId, MEMBERSHIP_ROLE_GRANTED, "GRANT",
                    String.valueOf(membershipId), resolvedTraceId, "角色不存在或未启用");
            throw new ServiceException("角色不存在或未启用", HttpStatus.NOT_FOUND);
        }
        if (membershipRepository.membershipRoleExists(tenantId, membershipId, roleId)
                || membershipRepository.grantMembershipRole(tenantId, membershipId, roleId) != 1)
        {
            auditFailure(tenantId, operatorId, MEMBERSHIP_ROLE_GRANTED, "GRANT",
                    String.valueOf(membershipId), resolvedTraceId, "角色已授予或授予冲突");
            throw new ServiceException("角色已授予或授予冲突", HttpStatus.CONFLICT);
        }
        long membershipVersion = versionService.incrementMembershipVersion(tenantId, membershipId);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("tenantId", tenantId);
        data.put("membershipId", membershipId);
        data.put("roleId", roleId);
        data.put("previousGranted", false);
        data.put("granted", true);
        data.put("membershipVersion", membershipVersion);
        String eventId = appendOutbox(tenantId, MEMBERSHIP_ROLE_GRANTED, "MEMBERSHIP",
                String.valueOf(membershipId), resolvedTraceId, operatorId, data);
        Map<String, Object> detail = new LinkedHashMap<>(data);
        detail.put("eventId", eventId);
        auditSuccess(tenantId, operatorId, MEMBERSHIP_ROLE_GRANTED, "GRANT",
                String.valueOf(membershipId), resolvedTraceId, detail);
        return eventId;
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

    private void auditSuccess(Long tenantId, Long operatorId, String businessType, String action,
            String businessId, String traceId, Map<String, Object> detail)
    {
        audit(tenantId, operatorId, businessType, action, businessId, "SUCCESS", traceId, detail);
    }

    private void auditFailure(Long tenantId, Long operatorId, String businessType, String action,
            String businessId, String traceId, String reason)
    {
        Map<String, Object> detail = new LinkedHashMap<>();
        detail.put("reason", reason);
        audit(tenantId, operatorId, businessType, action, businessId, "FAILURE", traceId, detail);
    }

    private void audit(Long tenantId, Long operatorId, String businessType, String action, String businessId,
            String resultStatus, String traceId, Map<String, Object> detail)
    {
        auditService.record(tenantId, operatorId, operatorId == null ? "SERVICE" : "USER", businessType,
                action, businessId, resultStatus, traceId, detail);
    }

    private static String resolveTraceId(String traceId)
    {
        return traceId == null || traceId.isBlank() ? "event-" + UUID.randomUUID() : traceId;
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
