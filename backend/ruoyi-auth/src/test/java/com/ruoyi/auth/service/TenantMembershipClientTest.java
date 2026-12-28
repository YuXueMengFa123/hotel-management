package com.ruoyi.auth.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import com.ruoyi.common.core.domain.R;
import com.ruoyi.common.core.exception.ServiceException;
import com.ruoyi.common.core.tenant.HotelContextClaims;
import com.ruoyi.common.core.tenant.HotelContextKey;
import com.ruoyi.common.core.tenant.HotelContextKeyRegistry;
import com.ruoyi.common.core.tenant.HotelContextSigner;
import com.ruoyi.common.core.tenant.HotelContextVerifier;
import com.ruoyi.common.core.tenant.PrincipalType;
import com.ruoyi.system.api.RemoteMembershipService;
import com.ruoyi.system.api.model.TenantMembership;

class TenantMembershipClientTest
{
    @Test
    void signsServiceContextForPlatformQuery() throws Exception
    {
        RemoteMembershipService remote = mock(RemoteMembershipService.class);
        KeyPair keyPair = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        HotelContextSigner signer = new HotelContextSigner("ruoyi-auth", "auth-1",
                keyPair.getPrivate());
        TenantMembershipClient client = new TenantMembershipClient(remote, signer);
        TenantMembership membership = new TenantMembership();
        membership.setTenantId(100L);
        membership.setMembershipId(200L);
        when(remote.listUserMemberships(eq(7L), anyString())).thenReturn(R.ok(List.of(membership)));

        List<TenantMembership> result = client.listUserMemberships(7L);

        assertEquals(1, result.size());
        ArgumentCaptor<String> contextCaptor = ArgumentCaptor.forClass(String.class);
        verify(remote).listUserMemberships(eq(7L), contextCaptor.capture());
        HotelContextVerifier verifier = new HotelContextVerifier(new HotelContextKeyRegistry(
                List.of(new HotelContextKey("auth-1", "ruoyi-auth", keyPair.getPublic()))),
                List.of("ruoyi-auth"));
        HotelContextClaims claims = verifier.verify(contextCaptor.getValue(), "hotel-platform");
        assertEquals(PrincipalType.SERVICE, claims.principalType());
        assertEquals("ruoyi-auth", claims.issuer());
        assertNull(claims.tenantId());
        assertNull(claims.membershipId());
        assertNull(claims.userId());
        assertEquals(60, claims.expiresAt() - claims.issuedAt());
    }

    @Test
    void failsClosedWithoutSigner()
    {
        RemoteMembershipService remote = mock(RemoteMembershipService.class);
        TenantMembershipClient client = new TenantMembershipClient(remote, (HotelContextSigner) null);

        ServiceException exception = assertThrows(ServiceException.class,
                () -> client.listUserMemberships(7L));
        assertEquals(503, exception.getCode());
        verifyNoInteractions(remote);
    }

    @Test
    void propagatesPlatformFailure() throws Exception
    {
        RemoteMembershipService remote = mock(RemoteMembershipService.class);
        KeyPair keyPair = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        TenantMembershipClient client = new TenantMembershipClient(remote,
                new HotelContextSigner("ruoyi-auth", "auth-1", keyPair.getPrivate()));
        when(remote.listUserMemberships(eq(7L), anyString())).thenReturn(R.fail("platform down"));

        ServiceException exception = assertThrows(ServiceException.class,
                () -> client.listUserMemberships(7L));
        assertEquals(503, exception.getCode());
    }
}
