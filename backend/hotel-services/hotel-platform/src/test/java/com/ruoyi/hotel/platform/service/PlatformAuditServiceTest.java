package com.ruoyi.hotel.platform.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import com.ruoyi.common.core.audit.AuditEvent;
import com.ruoyi.common.core.audit.HotelAuditClient;
import com.ruoyi.common.core.exception.ServiceException;

class PlatformAuditServiceTest
{
    private HotelAuditClient auditClient;
    private ObjectProvider<HotelAuditClient> provider;
    private PlatformAuditService auditService;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp()
    {
        auditClient = mock(HotelAuditClient.class);
        provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(auditClient);
        auditService = new PlatformAuditService(provider);
    }

    @Test
    void recordPassesAllRequiredColumns()
    {
        auditService.record(1001L, 9L, "USER", "TENANT_STATUS_CHANGED", "STATUS_CHANGE", "1001", "SUCCESS",
                "trace-1", new LinkedHashMap<>(Map.of("previousStatus", "ACTIVE")));

        AuditEvent event = capture();
        assertEquals(1001L, event.getTenantId());
        assertEquals(9L, event.getOperatorId());
        assertEquals("USER", event.getOperatorType());
        assertEquals("TENANT_STATUS_CHANGED", event.getBusinessType());
        assertEquals("STATUS_CHANGE", event.getAction());
        assertEquals("1001", event.getBusinessId());
        assertEquals("SUCCESS", event.getResultStatus());
        assertEquals("trace-1", event.getRequestId());
        assertEquals("ACTIVE", event.getDetail().get("previousStatus"));
        assertFalse(event.getDetail().containsKey("tenantIdReason"));
        assertFalse(event.getDetail().containsKey("operatorIdReason"));
    }

    @Test
    void recordAddsReasonsForNullTenantAndOperator()
    {
        auditService.record(null, null, "SERVICE", "MEMBERSHIP_ROLE_GRANTED", "GRANT", "2001", "FAILURE",
                "trace-2", null);

        AuditEvent event = capture();
        assertNull(event.getTenantId());
        assertNull(event.getOperatorId());
        assertNotNull(event.getDetail().get("tenantIdReason"));
        assertNotNull(event.getDetail().get("operatorIdReason"));
    }

    @Test
    void deniedEventCarriesVerifiedOperatorAndTrace()
    {
        auditService.recordDenied(9L, "trace-deny", "/platform/tenants/1002", "缺少平台级跨租户权限");

        AuditEvent event = capture();
        assertNull(event.getTenantId());
        assertEquals(9L, event.getOperatorId());
        assertEquals("USER", event.getOperatorType());
        assertEquals("ACCESS_DENIED", event.getBusinessType());
        assertEquals("ACCESS", event.getAction());
        assertEquals("/platform/tenants/1002", event.getBusinessId());
        assertEquals("DENIED", event.getResultStatus());
        assertEquals("trace-deny", event.getRequestId());
        assertEquals("/platform/tenants/1002", event.getDetail().get("targetPath"));
        assertTrue(String.valueOf(event.getDetail().get("tenantIdReason")).contains("没有单一当前租户"));
        assertFalse(event.getDetail().containsKey("operatorIdReason"));
    }

    @Test
    void deniedEventWithoutOperatorOrTraceStillProvidesReasonAndRequestId()
    {
        auditService.recordDenied(null, " ", "/platform/tenants/1002", "未通过上下文校验");

        AuditEvent event = capture();
        assertNull(event.getOperatorId());
        assertEquals("ANONYMOUS", event.getOperatorType());
        assertNotNull(event.getRequestId());
        assertFalse(event.getRequestId().isBlank());
        assertNotNull(event.getDetail().get("operatorIdReason"));
    }

    @Test
    void missingClientFailsClosedWith503()
    {
        when(provider.getIfAvailable()).thenReturn(null);
        PlatformAuditService withoutClient = new PlatformAuditService(provider);

        ServiceException ex = assertThrows(ServiceException.class,
                () -> withoutClient.record(1001L, 9L, "USER", "TENANT_STATUS_CHANGED", "STATUS_CHANGE", "1001",
                        "SUCCESS", "trace-3", null));
        assertEquals(503, ex.getCode());
        assertEquals("审计写入客户端未配置", ex.getMessage());
    }

    @Test
    void auditClientFailureIsNotSwallowed()
    {
        doThrow(new ServiceException("审计写入失败", 503)).when(auditClient).record(any(AuditEvent.class));

        ServiceException ex = assertThrows(ServiceException.class,
                () -> auditService.record(1001L, 9L, "USER", "TENANT_STATUS_CHANGED", "STATUS_CHANGE", "1001",
                        "SUCCESS", "trace-4", null));
        assertEquals(503, ex.getCode());
        assertEquals("审计写入失败", ex.getMessage());
    }

    private AuditEvent capture()
    {
        ArgumentCaptor<AuditEvent> captor = ArgumentCaptor.forClass(AuditEvent.class);
        verify(auditClient).record(captor.capture());
        return captor.getValue();
    }
}
