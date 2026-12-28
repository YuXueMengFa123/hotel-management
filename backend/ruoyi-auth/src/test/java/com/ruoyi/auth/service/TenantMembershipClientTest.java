package com.ruoyi.auth.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import com.ruoyi.common.core.domain.R;
import com.ruoyi.common.core.exception.ServiceException;
import com.ruoyi.common.core.tenant.HotelContextSigner;
import com.ruoyi.common.core.tenant.PrincipalType;
import com.ruoyi.common.core.tenant.TenantContext;
import com.ruoyi.common.core.tenant.TenantContextHolder;
import com.ruoyi.system.api.RemoteMembershipService;
import com.ruoyi.system.api.model.TenantMembership;

class TenantMembershipClientTest
{
    @AfterEach
    void clearContext()
    {
        TenantContextHolder.clear();
    }

    @Test
    void restoresServiceContextForPlatformQuery() throws Exception
    {
        RemoteMembershipService remote = mock(RemoteMembershipService.class);
        KeyPair keyPair = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        HotelContextSigner signer = new HotelContextSigner("ruoyi-auth", "auth-1",
                keyPair.getPrivate());
        TenantMembershipClient client = new TenantMembershipClient(remote, signer);
        TenantMembership membership = new TenantMembership();
        membership.setTenantId(100L);
        membership.setMembershipId(200L);
        AtomicReference<TenantContext> observed = new AtomicReference<>();
        when(remote.listUserMemberships(eq(7L))).thenAnswer(invocation -> {
            observed.set(TenantContextHolder.get());
            return R.ok(List.of(membership));
        });

        List<TenantMembership> result = client.listUserMemberships(7L);

        assertEquals(1, result.size());
        TenantContext context = observed.get();
        assertNotNull(context);
        assertEquals(PrincipalType.SERVICE, context.principalType());
        assertEquals("ruoyi-auth", context.origin());
        assertEquals("ruoyi-auth", context.clientSource());
        assertNull(context.tenantId());
        assertNull(context.membershipId());
        assertNull(context.userId());
        assertTrue(context.expiresAt() > Instant.now().getEpochSecond());
        assertNull(TenantContextHolder.get());
        verify(remote).listUserMemberships(eq(7L));
    }

    @Test
    void restoresPreviousContextAfterServiceCall() throws Exception
    {
        RemoteMembershipService remote = mock(RemoteMembershipService.class);
        KeyPair keyPair = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        HotelContextSigner signer = new HotelContextSigner("ruoyi-auth", "auth-1",
                keyPair.getPrivate());
        TenantMembershipClient client = new TenantMembershipClient(remote, signer);
        TenantContext previous = new TenantContext(PrincipalType.USER, 100L, 200L, 7L,
                "trace-user", null, "ADMIN_WEB", "ruoyi-gateway", 999L);
        TenantContextHolder.set(previous);
        when(remote.listUserMemberships(eq(7L))).thenReturn(R.ok(List.of()));

        try
        {
            client.listUserMemberships(7L);
            assertSame(previous, TenantContextHolder.get());
        }
        finally
        {
            TenantContextHolder.clear();
        }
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
        when(remote.listUserMemberships(eq(7L))).thenReturn(R.fail("platform down"));

        ServiceException exception = assertThrows(ServiceException.class,
                () -> client.listUserMemberships(7L));
        assertEquals(503, exception.getCode());
    }
}
