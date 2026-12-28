package com.ruoyi.hotel.platform.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Date;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import com.ruoyi.common.redis.service.TenantAuthzVersionService;
import com.ruoyi.hotel.platform.repository.PlatformMembershipRepository;
import com.ruoyi.system.api.model.TenantMembership;

class PlatformMembershipServiceTest
{
    private PlatformMembershipRepository repository;

    private TenantAuthzVersionService versionService;

    private PlatformMembershipService service;

    @BeforeEach
    void setUp()
    {
        repository = mock(PlatformMembershipRepository.class);
        versionService = mock(TenantAuthzVersionService.class);
        service = new PlatformMembershipService(repository, versionService);
    }

    @Test
    void keepsOnlyActiveMembershipsAndAttachesAuthorizationVersions()
    {
        TenantMembership active = membership(100L, 200L, "ACTIVE");
        active.setTenantVersion(null);
        active.setMembershipVersion(null);
        TenantMembership inactiveMembership = membership(101L, 201L, "DISABLED");
        TenantMembership inactiveTenant = membership(102L, 202L, "ACTIVE");
        inactiveTenant.setTenantStatus("DISABLED");
        TenantMembership expired = membership(103L, 203L, "ACTIVE");
        expired.setExpireTime(new Date(System.currentTimeMillis() - 1000));
        TenantMembership noRole = membership(104L, 204L, "ACTIVE");
        noRole.setRoles(Set.of());
        TenantMembership noScope = membership(105L, 205L, "ACTIVE");
        noScope.setDataScopeType(" ");
        when(repository.findByUserId(7L)).thenReturn(List.of(active, inactiveMembership, inactiveTenant,
                expired, noRole, noScope));
        when(versionService.getTenantVersion(100L)).thenReturn(2L);
        when(versionService.getMembershipVersion(100L, 200L)).thenReturn(3L);

        List<TenantMembership> result = service.listUserMemberships(7L);

        assertEquals(1, result.size());
        assertEquals(100L, result.get(0).getTenantId());
        assertEquals(2L, result.get(0).getTenantVersion());
        assertEquals(3L, result.get(0).getMembershipVersion());
        assertTrue(result.get(0).getRoles().contains("TENANT_ADMIN"));
        verify(versionService).getTenantVersion(100L);
        verify(versionService, never()).getTenantVersion(101L);
    }

    @Test
    void failsClosedWhenTenantAuthorizationVersionIsMissing()
    {
        TenantMembership active = membership(100L, 200L, "ACTIVE");
        when(repository.findByUserId(7L)).thenReturn(List.of(active));
        when(versionService.getTenantVersion(100L)).thenReturn(null);
        when(versionService.getMembershipVersion(100L, 200L)).thenReturn(1L);

        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> service.listUserMemberships(7L));

        assertEquals("Tenant authorization version is missing for membership 200", exception.getMessage());
    }

    @Test
    void failsClosedWhenMembershipAuthorizationVersionIsZero()
    {
        TenantMembership active = membership(100L, 200L, "ACTIVE");
        when(repository.findByUserId(7L)).thenReturn(List.of(active));
        when(versionService.getTenantVersion(100L)).thenReturn(1L);
        when(versionService.getMembershipVersion(100L, 200L)).thenReturn(0L);

        assertThrows(IllegalStateException.class, () -> service.listUserMemberships(7L));
    }

    @Test
    void returnsEmptyListWhenUserHasNoMembership()
    {
        when(repository.findByUserId(7L)).thenReturn(List.of());

        assertTrue(service.listUserMemberships(7L).isEmpty());
    }

    private TenantMembership membership(Long tenantId, Long membershipId, String membershipStatus)
    {
        TenantMembership membership = new TenantMembership();
        membership.setTenantId(tenantId);
        membership.setMembershipId(membershipId);
        membership.setTenantName("tenant-" + tenantId);
        membership.setTenantStatus("ACTIVE");
        membership.setMembershipStatus(membershipStatus);
        membership.setExpireTime(new Date(System.currentTimeMillis() + 60000));
        membership.setRoles(Set.of("TENANT_ADMIN"));
        membership.setPermissions(Set.of("hotel:order:list"));
        membership.setDataScopeType("ALL_MERCHANT");
        membership.setMerchantIds(Set.of());
        membership.setStoreIds(Set.of());
        return membership;
    }
}
