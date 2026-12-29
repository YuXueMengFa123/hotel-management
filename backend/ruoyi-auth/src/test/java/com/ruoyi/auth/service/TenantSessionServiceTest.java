package com.ruoyi.auth.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.Date;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import com.ruoyi.common.core.exception.ServiceException;
import com.ruoyi.common.redis.service.TenantAuthzVersionService;
import com.ruoyi.system.api.domain.SysUser;
import com.ruoyi.system.api.model.LoginUser;
import com.ruoyi.system.api.model.MerchantScopeData;
import com.ruoyi.system.api.model.TenantMembership;

class TenantSessionServiceTest
{
    private TenantMembershipClient membershipClient;

    private TenantAuthzVersionService versionService;

    private TenantMerchantScopeClient scopeClient;

    private TenantSessionService service;

    @BeforeEach
    void setUp()
    {
        membershipClient = mock(TenantMembershipClient.class);
        versionService = mock(TenantAuthzVersionService.class);
        scopeClient = mock(TenantMerchantScopeClient.class);
        service = new TenantSessionService(membershipClient, versionService, scopeClient);
    }

    @Test
    void selectsSingleValidMembershipOnLogin()
    {
        TenantMembership membership = membership(100L, 200L, 1L, 1L);
        when(membershipClient.listUserMemberships(7L)).thenReturn(List.of(membership));
        when(versionService.getTenantVersion(100L)).thenReturn(1L);
        when(versionService.getMembershipVersion(100L, 200L)).thenReturn(1L);

        LoginUser user = new LoginUser();
        user.setUserid(7L);
        service.applyLoginSelection(user, null, null);

        assertEquals(100L, user.getTenantId());
        assertEquals(200L, user.getMembershipId());
        assertEquals(1L, user.getTenantVersion());
        assertEquals(1L, user.getMembershipVersion());
        assertEquals("tenant-100", user.getTenantName());
        assertEquals("ALL_MERCHANT", user.getScopeType());
        assertEquals(Set.of("TENANT_ADMIN"), user.getTenantRoles());
        assertEquals(Set.of("hotel:order:list"), user.getTenantPermissions());
        assertEquals(1, user.getAvailableTenants().size());
        assertTrue(user.getScopeMerchantIds().isEmpty());
        assertTrue(user.getScopeStoreIds().isEmpty());
        verifyNoInteractions(scopeClient);
    }

    @Test
    void keepsSystemRbacWhenSelectingTenant()
    {
        TenantMembership membership = membership(100L, 200L, 1L, 1L);
        when(membershipClient.listUserMemberships(7L)).thenReturn(List.of(membership));
        when(versionService.getTenantVersion(100L)).thenReturn(1L);
        when(versionService.getMembershipVersion(100L, 200L)).thenReturn(1L);

        LoginUser user = new LoginUser();
        user.setUserid(7L);
        user.setRoles(Set.of("system-admin"));
        user.setPermissions(Set.of("system:user:list"));
        service.applyLoginSelection(user, 100L, 200L);

        assertEquals(Set.of("system-admin"), user.getRoles());
        assertEquals(Set.of("system:user:list"), user.getPermissions());
        assertEquals(Set.of("TENANT_ADMIN"), user.getTenantRoles());
        assertEquals(Set.of("hotel:order:list"), user.getTenantPermissions());
    }

    @Test
    void resolvesUserIdFromSysUserBeforeLoadingMemberships()
    {
        TenantMembership membership = membership(100L, 200L, 1L, 1L);
        when(membershipClient.listUserMemberships(7L)).thenReturn(List.of(membership));
        when(versionService.getTenantVersion(100L)).thenReturn(1L);
        when(versionService.getMembershipVersion(100L, 200L)).thenReturn(1L);

        SysUser sysUser = new SysUser();
        sysUser.setUserId(7L);
        sysUser.setUserName("tenant-user");
        LoginUser user = new LoginUser();
        user.setSysUser(sysUser);
        service.applyLoginSelection(user, null, null);

        assertEquals(7L, user.getUserid());
        verify(membershipClient).listUserMemberships(7L);
        assertEquals(100L, user.getTenantId());
    }

    @Test
    void leavesMultiTenantUserWithoutCurrentTenantButPreservesSystemRoles()
    {
        TenantMembership first = membership(100L, 200L, 1L, 1L);
        TenantMembership second = membership(101L, 201L, 1L, 1L);
        when(membershipClient.listUserMemberships(7L)).thenReturn(List.of(first, second));
        when(versionService.getTenantVersion(100L)).thenReturn(1L);
        when(versionService.getMembershipVersion(100L, 200L)).thenReturn(1L);
        when(versionService.getTenantVersion(101L)).thenReturn(1L);
        when(versionService.getMembershipVersion(101L, 201L)).thenReturn(1L);

        LoginUser user = new LoginUser();
        user.setUserid(7L);
        user.setRoles(Set.of("system-admin"));
        user.setPermissions(Set.of("system:user:list"));
        user.setTenantRoles(Set.of("STALE_TENANT_ROLE"));
        user.setTenantPermissions(Set.of("hotel:stale:list"));
        service.applyLoginSelection(user, null, null);

        assertNull(user.getTenantId());
        assertNull(user.getMembershipId());
        assertEquals(2, user.getAvailableTenants().size());
        assertEquals(Set.of("system-admin"), user.getRoles());
        assertEquals(Set.of("system:user:list"), user.getPermissions());
        assertTrue(user.getTenantRoles().isEmpty());
        assertTrue(user.getTenantPermissions().isEmpty());
    }

    @Test
    void leavesUserWithoutMembershipWithoutCurrentTenant()
    {
        when(membershipClient.listUserMemberships(7L)).thenReturn(List.of());

        LoginUser user = new LoginUser();
        user.setUserid(7L);
        user.setRoles(Set.of("system-admin"));
        user.setPermissions(Set.of("system:user:list"));
        service.applyLoginSelection(user, null, null);

        assertNull(user.getTenantId());
        assertNull(user.getMembershipId());
        assertTrue(user.getAvailableTenants().isEmpty());
        assertEquals(Set.of("system-admin"), user.getRoles());
        assertEquals(Set.of("system:user:list"), user.getPermissions());
        verifyNoInteractions(versionService);
    }

    @Test
    void rejectsExplicitSelectionThatIsNotAvailable()
    {
        when(membershipClient.listUserMemberships(7L)).thenReturn(List.of());
        LoginUser user = new LoginUser();
        user.setUserid(7L);

        ServiceException exception = assertThrows(ServiceException.class,
                () -> service.applyLoginSelection(user, 100L, 200L));
        assertEquals(403, exception.getCode());
        assertNull(user.getTenantId());
    }

    @Test
    void rejectsLoginWhenActiveMembershipVersionIsMissing()
    {
        TenantMembership membership = membership(100L, 200L, 1L, 1L);
        when(membershipClient.listUserMemberships(7L)).thenReturn(List.of(membership));
        when(versionService.getTenantVersion(100L)).thenReturn(null);
        when(versionService.getMembershipVersion(100L, 200L)).thenReturn(1L);

        LoginUser user = new LoginUser();
        user.setUserid(7L);

        ServiceException exception = assertThrows(ServiceException.class,
                () -> service.applyLoginSelection(user, null, null));
        assertEquals(401, exception.getCode());
        assertNull(user.getTenantId());
    }

    @Test
    void rejectsSelectorWithOnlyOneHalf()
    {
        LoginUser user = new LoginUser();
        user.setUserid(7L);

        ServiceException exception = assertThrows(ServiceException.class,
                () -> service.applyLoginSelection(user, 100L, null));
        assertEquals(400, exception.getCode());
        verifyNoInteractions(membershipClient);
    }

    @Test
    void rejectsSwitchWhenCurrentVersionHasMoved()
    {
        LoginUser user = currentUser(100L, 200L, 1L, 1L);
        when(versionService.getTenantVersion(100L)).thenReturn(2L);
        when(versionService.getMembershipVersion(100L, 200L)).thenReturn(1L);

        ServiceException exception = assertThrows(ServiceException.class,
                () -> service.switchTenant(user, 101L, 201L));
        assertEquals(401, exception.getCode());
        assertEquals(100L, user.getTenantId());
        verifyNoInteractions(membershipClient);
    }

    @Test
    void assignedMerchantScopeComesFromMerchantService()
    {
        TenantMembership membership = membership(100L, 200L, 1L, 1L);
        membership.setDataScopeType("ASSIGNED_MERCHANT");
        when(membershipClient.listUserMemberships(7L)).thenReturn(List.of(membership));
        when(versionService.getTenantVersion(100L)).thenReturn(1L);
        when(versionService.getMembershipVersion(100L, 200L)).thenReturn(1L);
        MerchantScopeData scope = scope(Set.of(11L, 12L), Set.of(12L), Set.of(501L));
        when(scopeClient.getUserScope(100L, 200L, 7L)).thenReturn(scope);

        LoginUser user = new LoginUser();
        user.setUserid(7L);
        service.applyLoginSelection(user, 100L, 200L);

        assertEquals("ASSIGNED_MERCHANT", user.getScopeType());
        assertEquals(Set.of(11L, 12L), user.getScopeMerchantIds());
        assertTrue(user.getScopeStoreIds().isEmpty());
        verify(scopeClient).getUserScope(100L, 200L, 7L);
    }

    @Test
    void assignedStoreScopeUsesStoreMerchantsAndStores()
    {
        TenantMembership membership = membership(100L, 200L, 1L, 1L);
        membership.setDataScopeType("ASSIGNED_STORE");
        when(membershipClient.listUserMemberships(7L)).thenReturn(List.of(membership));
        when(versionService.getTenantVersion(100L)).thenReturn(1L);
        when(versionService.getMembershipVersion(100L, 200L)).thenReturn(1L);
        MerchantScopeData scope = scope(Set.of(11L, 12L), Set.of(12L), Set.of(501L, 502L));
        when(scopeClient.getUserScope(100L, 200L, 7L)).thenReturn(scope);

        LoginUser user = new LoginUser();
        user.setUserid(7L);
        service.applyLoginSelection(user, 100L, 200L);

        assertEquals("ASSIGNED_STORE", user.getScopeType());
        assertEquals(Set.of(12L), user.getScopeMerchantIds());
        assertEquals(Set.of(501L, 502L), user.getScopeStoreIds());
        verify(scopeClient).getUserScope(100L, 200L, 7L);
    }

    @Test
    void scopeLookupFailureDoesNotMutateCurrentTenant()
    {
        LoginUser user = currentUser(100L, 200L, 1L, 1L);
        user.setScopeType("ALL_MERCHANT");
        user.setScopeMerchantIds(Set.of(11L));
        user.setScopeStoreIds(Set.of(501L));
        TenantMembership target = membership(101L, 201L, 2L, 3L);
        target.setDataScopeType("ASSIGNED_STORE");
        when(versionService.getTenantVersion(100L)).thenReturn(1L);
        when(versionService.getMembershipVersion(100L, 200L)).thenReturn(1L);
        when(versionService.getTenantVersion(101L)).thenReturn(2L);
        when(versionService.getMembershipVersion(101L, 201L)).thenReturn(3L);
        when(membershipClient.listUserMemberships(7L)).thenReturn(List.of(target));
        when(scopeClient.getUserScope(101L, 201L, 7L))
                .thenThrow(new ServiceException("查询商户数据范围失败", 503));

        ServiceException exception = assertThrows(ServiceException.class,
                () -> service.switchTenant(user, 101L, 201L));

        assertEquals(503, exception.getCode());
        assertEquals(100L, user.getTenantId());
        assertEquals(200L, user.getMembershipId());
        assertEquals("ALL_MERCHANT", user.getScopeType());
        assertEquals(Set.of(11L), user.getScopeMerchantIds());
        assertEquals(Set.of(501L), user.getScopeStoreIds());
    }

    private MerchantScopeData scope(Set<Long> merchantIds, Set<Long> storeMerchantIds, Set<Long> storeIds)
    {
        MerchantScopeData scope = new MerchantScopeData();
        scope.setMerchantIds(merchantIds);
        scope.setStoreMerchantIds(storeMerchantIds);
        scope.setStoreIds(storeIds);
        return scope;
    }

    @Test
    void switchesToAnotherValidMembership()
    {
        LoginUser user = currentUser(100L, 200L, 1L, 1L);
        TenantMembership target = membership(101L, 201L, 2L, 3L);
        when(versionService.getTenantVersion(100L)).thenReturn(1L);
        when(versionService.getMembershipVersion(100L, 200L)).thenReturn(1L);
        when(versionService.getTenantVersion(101L)).thenReturn(2L);
        when(versionService.getMembershipVersion(101L, 201L)).thenReturn(3L);
        when(membershipClient.listUserMemberships(7L)).thenReturn(List.of(target));

        service.switchTenant(user, 101L, 201L);

        assertEquals(101L, user.getTenantId());
        assertEquals(201L, user.getMembershipId());
        assertEquals(2L, user.getTenantVersion());
        assertEquals(3L, user.getMembershipVersion());
        assertEquals("tenant-101", user.getTenantName());
        assertEquals(Set.of("TENANT_ADMIN"), user.getTenantRoles());
        assertEquals(Set.of("hotel:order:list"), user.getTenantPermissions());
        assertTrue(user.getScopeMerchantIds().isEmpty());
    }

    private LoginUser currentUser(Long tenantId, Long membershipId, Long tenantVersion,
            Long membershipVersion)
    {
        LoginUser user = new LoginUser();
        user.setUserid(7L);
        user.setTenantId(tenantId);
        user.setMembershipId(membershipId);
        user.setTenantVersion(tenantVersion);
        user.setMembershipVersion(membershipVersion);
        return user;
    }

    private TenantMembership membership(Long tenantId, Long membershipId, Long tenantVersion,
            Long membershipVersion)
    {
        TenantMembership membership = new TenantMembership();
        membership.setTenantId(tenantId);
        membership.setMembershipId(membershipId);
        membership.setTenantName("tenant-" + tenantId);
        membership.setTenantStatus("ACTIVE");
        membership.setMembershipStatus("ACTIVE");
        membership.setTenantVersion(tenantVersion);
        membership.setMembershipVersion(membershipVersion);
        membership.setExpireTime(new Date(System.currentTimeMillis() + 60000));
        membership.setRoles(Set.of("TENANT_ADMIN"));
        membership.setPermissions(Set.of("hotel:order:list"));
        membership.setDataScopeType("ALL_MERCHANT");
        return membership;
    }
}
