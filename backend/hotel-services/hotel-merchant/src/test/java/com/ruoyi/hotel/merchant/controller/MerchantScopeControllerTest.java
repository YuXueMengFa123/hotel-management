package com.ruoyi.hotel.merchant.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import com.ruoyi.common.core.constant.HttpStatus;
import com.ruoyi.common.core.domain.R;
import com.ruoyi.common.core.tenant.PrincipalType;
import com.ruoyi.common.core.tenant.TenantContext;
import com.ruoyi.common.core.tenant.TenantContextHolder;
import com.ruoyi.hotel.merchant.repository.MerchantScopeRepository;
import com.ruoyi.system.api.model.MerchantScopeData;

class MerchantScopeControllerTest
{
    @AfterEach
    void clearContext()
    {
        TenantContextHolder.clear();
    }

    @Test
    void rejectsMissingContext()
    {
        MerchantScopeRepository repository = mock(MerchantScopeRepository.class);
        MerchantScopeController controller = new MerchantScopeController(repository);

        R<MerchantScopeData> result = controller.getUserScope(7L);

        assertEquals(HttpStatus.FORBIDDEN, result.getCode());
        verifyNoInteractions(repository);
    }

    @Test
    void rejectsUserPrincipal()
    {
        TenantContextHolder.set(new TenantContext(PrincipalType.USER, 100L, 200L, 7L,
                "trace", null, "ADMIN_WEB", "ruoyi-gateway", Long.MAX_VALUE));
        MerchantScopeRepository repository = mock(MerchantScopeRepository.class);
        MerchantScopeController controller = new MerchantScopeController(repository);

        R<MerchantScopeData> result = controller.getUserScope(7L);

        assertEquals(HttpStatus.FORBIDDEN, result.getCode());
        verifyNoInteractions(repository);
    }

    @Test
    void returnsScopeForServiceContextInTenant()
    {
        TenantContextHolder.set(new TenantContext(PrincipalType.SERVICE, 100L, 200L, 7L,
                "trace", null, "ruoyi-auth", "ruoyi-auth", Long.MAX_VALUE));
        MerchantScopeRepository repository = mock(MerchantScopeRepository.class);
        MerchantScopeData scope = new MerchantScopeData();
        scope.setMerchantIds(Set.of(11L, 12L));
        when(repository.findUserScope(7L)).thenReturn(scope);
        MerchantScopeController controller = new MerchantScopeController(repository);

        R<MerchantScopeData> result = controller.getUserScope(7L);

        assertEquals(R.SUCCESS, result.getCode());
        assertEquals(Set.of(11L, 12L), result.getData().getMerchantIds());
    }

    @Test
    void rejectsInvalidUserId()
    {
        TenantContextHolder.set(new TenantContext(PrincipalType.SERVICE, 100L, 200L, 7L,
                "trace", null, "ruoyi-auth", "ruoyi-auth", Long.MAX_VALUE));
        MerchantScopeRepository repository = mock(MerchantScopeRepository.class);
        MerchantScopeController controller = new MerchantScopeController(repository);

        R<MerchantScopeData> result = controller.getUserScope(0L);

        assertEquals(HttpStatus.BAD_REQUEST, result.getCode());
        verifyNoInteractions(repository);
    }

    @Test
    void rejectsPathUserIdThatDiffersFromServiceContext()
    {
        TenantContextHolder.set(new TenantContext(PrincipalType.SERVICE, 100L, 200L, 7L,
                "trace", null, "ruoyi-auth", "ruoyi-auth", Long.MAX_VALUE));
        MerchantScopeRepository repository = mock(MerchantScopeRepository.class);
        MerchantScopeController controller = new MerchantScopeController(repository);

        R<MerchantScopeData> result = controller.getUserScope(8L);

        assertEquals(HttpStatus.FORBIDDEN, result.getCode());
        verifyNoInteractions(repository);
    }

    @Test
    void rejectsServiceContextWithoutMembershipOrUserBinding()
    {
        TenantContextHolder.set(new TenantContext(PrincipalType.SERVICE, 100L, null, 7L,
                "trace", null, "ruoyi-auth", "ruoyi-auth", Long.MAX_VALUE));
        MerchantScopeRepository repository = mock(MerchantScopeRepository.class);
        MerchantScopeController controller = new MerchantScopeController(repository);
        assertEquals(HttpStatus.FORBIDDEN, controller.getUserScope(7L).getCode());

        TenantContextHolder.set(new TenantContext(PrincipalType.SERVICE, 100L, 200L, null,
                "trace", null, "ruoyi-auth", "ruoyi-auth", Long.MAX_VALUE));
        assertEquals(HttpStatus.FORBIDDEN, controller.getUserScope(7L).getCode());
        verifyNoInteractions(repository);
    }
}
