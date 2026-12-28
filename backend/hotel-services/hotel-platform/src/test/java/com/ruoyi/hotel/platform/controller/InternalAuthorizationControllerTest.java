package com.ruoyi.hotel.platform.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import com.ruoyi.common.core.domain.R;
import com.ruoyi.common.core.exception.ServiceException;
import com.ruoyi.common.core.tenant.HotelContextClaims;
import com.ruoyi.common.core.tenant.HotelContextVerificationException;
import com.ruoyi.common.core.tenant.HotelContextVerifier;
import com.ruoyi.common.core.tenant.PrincipalType;
import com.ruoyi.common.core.tenant.TenantScope;
import com.ruoyi.hotel.platform.service.PlatformAuthorizationService;

class InternalAuthorizationControllerTest
{
    private HotelContextVerifier verifier;

    private PlatformAuthorizationService authorizationService;

    private InternalAuthorizationController controller;

    @BeforeEach
    void setUp()
    {
        verifier = mock(HotelContextVerifier.class);
        authorizationService = mock(PlatformAuthorizationService.class);
        controller = new InternalAuthorizationController(verifier, authorizationService);
    }

    @Test
    void updatesTenantStatusWithVerifiedServiceContext()
    {
        when(verifier.verify("service-context", "hotel-platform")).thenReturn(claims());
        when(authorizationService.updateTenantStatus(1001L, "DISABLED", "trace-service", null))
                .thenReturn("event-id");

        R<String> result = controller.updateTenantStatus(1001L, "DISABLED", "service-context");

        assertEquals(R.SUCCESS, result.getCode());
        assertEquals("event-id", result.getData());
        verify(authorizationService).updateTenantStatus(1001L, "DISABLED", "trace-service", null);
    }

    @Test
    void rejectsUserContextOnStateChangeEndpoint()
    {
        when(verifier.verify("user-context", "hotel-platform")).thenThrow(
                new HotelContextVerificationException("forbidden"));

        R<String> result = controller.updateTenantStatus(1001L, "DISABLED", "user-context");

        assertEquals(403, result.getCode());
        verifyNoInteractions(authorizationService);
    }

    @Test
    void forwardsServiceValidationFailure()
    {
        when(verifier.verify("service-context", "hotel-platform")).thenReturn(claims());
        when(authorizationService.updateMembershipStatus(1001L, 2001L, "DISABLED", "trace-service", null))
                .thenThrow(new ServiceException("not found", 404));

        R<String> result = controller.updateMembershipStatus(1001L, 2001L, "DISABLED", "service-context");

        assertEquals(404, result.getCode());
        assertEquals("not found", result.getMsg());
    }

    private HotelContextClaims claims()
    {
        return HotelContextClaims.builder()
                .version(1)
                .issuer("ruoyi-auth")
                .audience("hotel-platform")
                .origin("ruoyi-auth")
                .principalType(PrincipalType.SERVICE)
                .traceId("trace-service")
                .scope(new TenantScope("ALL_MERCHANT", Set.of(), Set.of()))
                .clientSource("ruoyi-auth")
                .issuedAt(1700000000L)
                .expiresAt(1700000060L)
                .build();
    }
}
