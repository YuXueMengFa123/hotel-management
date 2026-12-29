package com.ruoyi.hotel.platform.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.common.core.exception.ServiceException;
import com.ruoyi.common.redis.service.TenantAuthzVersionService;
import com.ruoyi.hotel.platform.repository.PlatformMembershipRepository;
import com.ruoyi.hotel.platform.repository.PlatformOutboxRepository;

class PlatformAuthorizationServiceTest
{
    private PlatformMembershipRepository membershipRepository;

    private PlatformOutboxRepository outboxRepository;

    private TenantAuthzVersionService versionService;

    private PlatformAuditService auditService;

    private PlatformAuthorizationService service;

    @BeforeEach
    void setUp()
    {
        membershipRepository = mock(PlatformMembershipRepository.class);
        outboxRepository = mock(PlatformOutboxRepository.class);
        versionService = mock(TenantAuthzVersionService.class);
        auditService = mock(PlatformAuditService.class);
        service = new PlatformAuthorizationService(membershipRepository, outboxRepository, versionService,
                new ObjectMapper(), auditService);
    }

    @Test
    void tenantStatusChangeIncrementsVersionAndWritesOutbox()
    {
        when(membershipRepository.findTenantStatus(1001L)).thenReturn("ACTIVE");
        when(membershipRepository.updateTenantStatus(1001L, "DISABLED")).thenReturn(1);
        when(versionService.incrementTenantVersion(1001L)).thenReturn(4L);

        String eventId = service.updateTenantStatus(1001L, "DISABLED", "trace-1", 9L);

        ArgumentCaptor<String> payload = ArgumentCaptor.forClass(String.class);
        verify(outboxRepository).insert(anyLong(), eq(1001L), eq(9L), eq("trace-1"), eq(eventId),
                eq("TENANT"), eq("1001"), eq("TENANT_STATUS_CHANGED"), payload.capture(), any(Instant.class));
        assertTrue(payload.getValue().contains("\"eventVersion\":1"));
        assertTrue(payload.getValue().contains("\"sourceService\":\"hotel-platform\""));
        assertTrue(payload.getValue().contains("\"status\":\"DISABLED\""));
        assertTrue(payload.getValue().contains("\"tenantVersion\":4"));
        assertTrue(payload.getValue().contains("\"previousStatus\":\"ACTIVE\""));
        verify(versionService).incrementTenantVersion(1001L);
        verify(auditService).record(eq(1001L), eq(9L), eq("USER"), eq("TENANT_STATUS_CHANGED"),
                eq("STATUS_CHANGE"), eq("1001"), eq("SUCCESS"), eq("trace-1"), any());
    }

    @Test
    void membershipStatusChangeIncrementsMembershipVersion()
    {
        when(membershipRepository.findMembershipStatus(1001L, 2001L)).thenReturn("ACTIVE");
        when(membershipRepository.updateMembershipStatus(1001L, 2001L, "DISABLED")).thenReturn(1);
        when(versionService.incrementMembershipVersion(1001L, 2001L)).thenReturn(8L);

        service.updateMembershipStatus(1001L, 2001L, "DISABLED", "trace-2", null);

        verify(outboxRepository).insert(anyLong(), eq(1001L), isNull(), eq("trace-2"), any(String.class),
                eq("MEMBERSHIP"), eq("2001"), eq("MEMBERSHIP_STATUS_CHANGED"), any(String.class),
                any(Instant.class));
        verify(versionService).incrementMembershipVersion(1001L, 2001L);
        verify(versionService, never()).incrementTenantVersion(anyLong());
    }

    @Test
    void roleRevokeIsExactAndWritesEvent()
    {
        when(membershipRepository.revokeMembershipRole(1001L, 2001L, 3001L)).thenReturn(1);
        when(versionService.incrementMembershipVersion(1001L, 2001L)).thenReturn(9L);

        service.revokeMembershipRole(1001L, 2001L, 3001L, "trace-3", null);

        verify(outboxRepository).insert(anyLong(), eq(1001L), isNull(), eq("trace-3"), any(String.class),
                eq("MEMBERSHIP"), eq("2001"), eq("MEMBERSHIP_ROLE_REVOKED"), any(String.class),
                any(Instant.class));
    }

    @Test
    void rejectsZeroRowUpdateWithoutChangingVersion()
    {
        when(membershipRepository.updateTenantStatus(404L, "DISABLED")).thenReturn(0);

        ServiceException exception = assertThrows(ServiceException.class,
                () -> service.updateTenantStatus(404L, "DISABLED", "trace", null));

        assertEquals(404, exception.getCode());
        verify(versionService, never()).incrementTenantVersion(404L);
        verify(outboxRepository, never()).insert(anyLong(), any(), any(), any(), any(), any(), any(), any(),
                any(), any());
    }

    @Test
    void acceptsOnlyActiveOrDisabledStatus()
    {
        ServiceException exception = assertThrows(ServiceException.class,
                () -> service.updateTenantStatus(1001L, "DELETED", "trace", null));

        assertEquals(400, exception.getCode());
        verify(membershipRepository, never()).updateTenantStatus(anyLong(), any());
    }

    @Test
    void grantRoleWritesGrantEventAndAudit()
    {
        when(membershipRepository.membershipExists(1001L, 2001L)).thenReturn(true);
        when(membershipRepository.activeRoleExists(1001L, 3001L)).thenReturn(true);
        when(membershipRepository.membershipRoleExists(1001L, 2001L, 3001L)).thenReturn(false);
        when(membershipRepository.grantMembershipRole(1001L, 2001L, 3001L)).thenReturn(1);
        when(versionService.incrementMembershipVersion(1001L, 2001L)).thenReturn(10L);

        service.grantMembershipRole(1001L, 2001L, 3001L, "trace-grant", 9L);

        verify(outboxRepository).insert(anyLong(), eq(1001L), eq(9L), eq("trace-grant"), any(String.class),
                eq("MEMBERSHIP"), eq("2001"), eq("MEMBERSHIP_ROLE_GRANTED"), any(String.class),
                any(Instant.class));
        verify(versionService).incrementMembershipVersion(1001L, 2001L);
        verify(auditService).record(eq(1001L), eq(9L), eq("USER"), eq("MEMBERSHIP_ROLE_GRANTED"),
                eq("GRANT"), eq("2001"), eq("SUCCESS"), eq("trace-grant"), any());
    }

    @Test
    void grantExistingRoleIsRejectedAndAudited()
    {
        when(membershipRepository.membershipExists(1001L, 2001L)).thenReturn(true);
        when(membershipRepository.activeRoleExists(1001L, 3001L)).thenReturn(true);
        when(membershipRepository.membershipRoleExists(1001L, 2001L, 3001L)).thenReturn(true);

        ServiceException exception = assertThrows(ServiceException.class,
                () -> service.grantMembershipRole(1001L, 2001L, 3001L, "trace-grant", 9L));

        assertEquals(409, exception.getCode());
        verify(versionService, never()).incrementMembershipVersion(anyLong(), anyLong());
        verify(auditService).record(eq(1001L), eq(9L), eq("USER"), eq("MEMBERSHIP_ROLE_GRANTED"),
                eq("GRANT"), eq("2001"), eq("FAILURE"), eq("trace-grant"), any());
    }

    @Test
    void auditFailureAbortsStatusChange()
    {
        when(membershipRepository.findTenantStatus(1001L)).thenReturn("ACTIVE");
        when(membershipRepository.updateTenantStatus(1001L, "DISABLED")).thenReturn(1);
        when(versionService.incrementTenantVersion(1001L)).thenReturn(4L);
        doThrow(new ServiceException("审计写入失败", 503)).when(auditService).record(eq(1001L), eq(9L),
                eq("USER"), eq("TENANT_STATUS_CHANGED"), eq("STATUS_CHANGE"), eq("1001"), eq("SUCCESS"),
                eq("trace-1"), any());

        ServiceException exception = assertThrows(ServiceException.class,
                () -> service.updateTenantStatus(1001L, "DISABLED", "trace-1", 9L));

        assertEquals(503, exception.getCode());
    }
}
