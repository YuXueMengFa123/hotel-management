package com.ruoyi.hotel.platform.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import com.ruoyi.common.core.domain.R;
import com.ruoyi.common.core.tenant.HotelContextClaims;
import com.ruoyi.common.core.tenant.HotelContextVerificationException;
import com.ruoyi.common.core.tenant.HotelContextVerifier;
import com.ruoyi.common.core.tenant.PrincipalType;
import com.ruoyi.common.core.tenant.TenantScope;
import com.ruoyi.hotel.platform.service.PlatformMembershipService;
import com.ruoyi.system.api.model.TenantMembership;

class InternalMembershipControllerTest
{
    private HotelContextVerifier verifier;

    private PlatformMembershipService membershipService;

    private InternalMembershipController controller;

    @BeforeEach
    void setUp()
    {
        verifier = mock(HotelContextVerifier.class);
        membershipService = mock(PlatformMembershipService.class);
        controller = new InternalMembershipController(verifier, membershipService);
    }

    @Test
    void returnsMembershipsForVerifiedServiceContext()
    {
        TenantMembership membership = new TenantMembership();
        membership.setTenantId(100L);
        membership.setMembershipId(200L);
        when(verifier.verify("service-context", "hotel-platform"))
                .thenReturn(claims(PrincipalType.SERVICE));
        when(membershipService.listUserMemberships(7L)).thenReturn(List.of(membership));

        R<List<TenantMembership>> result = controller.listUserMemberships(7L, "service-context");

        assertEquals(R.SUCCESS, result.getCode());
        assertEquals(List.of(membership), result.getData());
        verify(membershipService).listUserMemberships(7L);
    }

    @Test
    void rejectsInvalidInternalContext()
    {
        when(verifier.verify("bad-context", "hotel-platform"))
                .thenThrow(new HotelContextVerificationException("invalid"));

        R<List<TenantMembership>> result = controller.listUserMemberships(7L, "bad-context");

        assertEquals(403, result.getCode());
        verifyNoInteractions(membershipService);
    }

    @Test
    void rejectsUserContextOnInternalEndpoint()
    {
        when(verifier.verify("user-context", "hotel-platform"))
                .thenReturn(claims(PrincipalType.USER));

        R<List<TenantMembership>> result = controller.listUserMemberships(7L, "user-context");

        assertEquals(403, result.getCode());
        verifyNoInteractions(membershipService);
    }

    private HotelContextClaims claims(PrincipalType principalType)
    {
        HotelContextClaims.Builder builder = HotelContextClaims.builder()
                .version(1)
                .issuer("ruoyi-auth")
                .audience("hotel-platform")
                .origin("ruoyi-auth")
                .principalType(principalType)
                .traceId("trace-1")
                .scope(new TenantScope("ALL_MERCHANT", Set.of(), Set.of()))
                .clientSource("ruoyi-auth")
                .issuedAt(1700000000L)
                .expiresAt(1700000060L);
        if (principalType == PrincipalType.USER)
        {
            builder.tenantId(100L).membershipId(200L).userId(7L);
        }
        return builder.build();
    }
}
