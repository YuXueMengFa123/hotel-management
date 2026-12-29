package com.ruoyi.hotel.ops.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.ruoyi.common.core.audit.AuditEvent;
import com.ruoyi.common.core.domain.R;
import com.ruoyi.common.core.exception.ServiceException;
import com.ruoyi.common.core.tenant.HotelContextClaims;
import com.ruoyi.common.core.tenant.HotelContextVerificationException;
import com.ruoyi.common.core.tenant.HotelContextVerifier;
import com.ruoyi.common.core.tenant.PrincipalType;
import com.ruoyi.hotel.ops.service.AuditService;

class InternalAuditControllerTest
{
    private HotelContextVerifier verifier;
    private AuditService auditService;
    private InternalAuditController controller;

    @BeforeEach
    void setUp()
    {
        verifier = mock(HotelContextVerifier.class);
        auditService = mock(AuditService.class);
        controller = new InternalAuditController(verifier, auditService);
    }

    @Test
    void acceptsOnlyVerifiedServiceContext()
    {
        AuditEvent event = new AuditEvent();
        when(verifier.verify("service-token", "hotel-ops")).thenReturn(claims(PrincipalType.SERVICE));
        when(auditService.record(event)).thenReturn(88L);

        R<Long> result = controller.record(event, "service-token");

        assertEquals(R.SUCCESS, result.getCode());
        assertEquals(88L, result.getData());
        verify(auditService).record(event);
    }

    @Test
    void rejectsUserContextWithoutWritingAudit()
    {
        when(verifier.verify("user-token", "hotel-ops")).thenReturn(claims(PrincipalType.USER));

        R<Long> result = controller.record(new AuditEvent(), "user-token");

        assertEquals(403, result.getCode());
        assertNull(result.getData());
        verifyNoInteractions(auditService);
    }

    @Test
    void rejectsInvalidContextWithoutWritingAudit()
    {
        when(verifier.verify(any(), eq("hotel-ops")))
                .thenThrow(new HotelContextVerificationException("invalid"));

        R<Long> result = controller.record(new AuditEvent(), "bad-token");

        assertEquals(403, result.getCode());
        verifyNoInteractions(auditService);
    }

    @Test
    void returnsServiceFailureCodeFromAuditRecord()
    {
        when(verifier.verify("service-token", "hotel-ops")).thenReturn(claims(PrincipalType.SERVICE));
        when(auditService.record(any(AuditEvent.class))).thenThrow(new ServiceException("tenantId 为空时必须填写原因", 400));

        R<Long> result = controller.record(new AuditEvent(), "service-token");

        assertEquals(400, result.getCode());
        assertEquals("tenantId 为空时必须填写原因", result.getMsg());
    }

    private static HotelContextClaims claims(PrincipalType type)
    {
        return HotelContextClaims.builder()
                .issuer("ruoyi-auth")
                .audience("hotel-ops")
                .origin("ruoyi-auth")
                .principalType(type)
                .userId(9L)
                .traceId("trace-controller")
                .clientSource("INTERNAL")
                .issuedAt(1L)
                .expiresAt(9999999999L)
                .build();
    }
}
