package com.ruoyi.auth.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import com.ruoyi.common.core.domain.R;
import com.ruoyi.common.core.exception.ServiceException;
import com.ruoyi.common.core.tenant.HotelContextSigner;
import com.ruoyi.common.core.tenant.PrincipalType;
import com.ruoyi.common.core.tenant.TenantContext;
import com.ruoyi.common.core.tenant.TenantContextHolder;
import com.ruoyi.system.api.RemoteMerchantScopeService;
import com.ruoyi.system.api.model.MerchantScopeData;

class TenantMerchantScopeClientTest
{
    @AfterEach
    void clearContext()
    {
        TenantContextHolder.clear();
    }

    @Test
    void usesServiceContextWithValidatedTenantAndRestoresPreviousContext() throws Exception
    {
        RemoteMerchantScopeService remote = mock(RemoteMerchantScopeService.class);
        KeyPair keyPair = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        TenantMerchantScopeClient client = new TenantMerchantScopeClient(remote,
                new HotelContextSigner("ruoyi-auth", "auth-1", keyPair.getPrivate()));
        MerchantScopeData expected = new MerchantScopeData();
        expected.setMerchantIds(Set.of(11L, 12L));
        TenantContext previous = new TenantContext(PrincipalType.USER, 100L, 200L, 7L,
                "trace-user", null, "ADMIN_WEB", "ruoyi-gateway", 999L);
        TenantContextHolder.set(previous);
        AtomicReference<TenantContext> observed = new AtomicReference<>();
        when(remote.getUserScope(eq(7L))).thenAnswer(invocation -> {
            observed.set(TenantContextHolder.get());
            return R.ok(expected);
        });

        try
        {
            MerchantScopeData result = client.getUserScope(100L, 200L, 7L);

            assertEquals(expected, result);
            TenantContext context = observed.get();
            assertNotNull(context);
            assertEquals(PrincipalType.SERVICE, context.principalType());
            assertEquals(100L, context.tenantId());
            assertEquals(200L, context.membershipId());
            assertEquals(7L, context.userId());
            assertEquals("ruoyi-auth", context.origin());
            assertNotNull(context.traceId());
            assertSame(previous, TenantContextHolder.get());
            verify(remote).getUserScope(eq(7L));
        }
        finally
        {
            TenantContextHolder.clear();
        }
    }

    @Test
    void requiresTenantContextParameters()
    {
        RemoteMerchantScopeService remote = mock(RemoteMerchantScopeService.class);
        TenantMerchantScopeClient client = new TenantMerchantScopeClient(remote, (HotelContextSigner) null);

        ServiceException exception = assertThrows(ServiceException.class,
                () -> client.getUserScope(100L, 200L, null));
        assertEquals(400, exception.getCode());
        verifyNoInteractions(remote);
    }

    @Test
    void failsClosedWithoutSigner()
    {
        RemoteMerchantScopeService remote = mock(RemoteMerchantScopeService.class);
        TenantMerchantScopeClient client = new TenantMerchantScopeClient(remote, (HotelContextSigner) null);

        ServiceException exception = assertThrows(ServiceException.class,
                () -> client.getUserScope(100L, 200L, 7L));
        assertEquals(503, exception.getCode());
        verifyNoInteractions(remote);
    }

    @Test
    void propagatesMerchantFailureAsUnavailable() throws Exception
    {
        RemoteMerchantScopeService remote = mock(RemoteMerchantScopeService.class);
        KeyPair keyPair = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        TenantMerchantScopeClient client = new TenantMerchantScopeClient(remote,
                new HotelContextSigner("ruoyi-auth", "auth-1", keyPair.getPrivate()));
        when(remote.getUserScope(eq(7L))).thenReturn(R.fail("merchant down"));

        ServiceException exception = assertThrows(ServiceException.class,
                () -> client.getUserScope(100L, 200L, 7L));
        assertEquals(503, exception.getCode());
        assertNull(TenantContextHolder.get());
    }
}
