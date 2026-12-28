package com.ruoyi.auth.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import com.ruoyi.auth.form.LoginBody;
import com.ruoyi.auth.form.TenantSwitchBody;
import com.ruoyi.auth.service.AuthAuditService;
import com.ruoyi.auth.service.SysLoginService;
import com.ruoyi.auth.service.TenantSessionService;
import com.ruoyi.common.core.domain.R;
import com.ruoyi.common.core.exception.ServiceException;
import com.ruoyi.common.security.service.TokenService;
import com.ruoyi.system.api.model.LoginUser;
import com.ruoyi.system.api.model.TenantMembership;

@ExtendWith(MockitoExtension.class)
class TokenControllerTest
{
    @Mock
    private TokenService tokenService;

    @Mock
    private SysLoginService sysLoginService;

    @Mock
    private TenantSessionService tenantSessionService;

    @Mock
    private AuthAuditService authAuditService;

    @InjectMocks
    private TokenController controller;

    private LoginUser user;

    @BeforeEach
    void setUp()
    {
        user = new LoginUser();
        user.setUserid(7L);
        user.setUsername("alice");
        user.setTenantId(100L);
        user.setMembershipId(200L);
        user.setTenantName("tenant-100");
        TenantMembership membership = new TenantMembership();
        membership.setTenantId(100L);
        membership.setMembershipId(200L);
        membership.setTenantName("tenant-100");
        user.setAvailableTenants(List.of(membership));
    }

    @Test
    void loginPassesTenantSelectorAndReturnsTenantContext()
    {
        LoginBody form = new LoginBody();
        form.setUsername("alice");
        form.setPassword("secret");
        form.setTenantId(100L);
        form.setMembershipId(200L);
        when(sysLoginService.login("alice", "secret", 100L, 200L)).thenReturn(user);
        Map<String, Object> token = new LinkedHashMap<>();
        token.put("access_token", "token-1");
        when(tokenService.createToken(user)).thenReturn(token);

        R<?> result = controller.login(form);

        assertEquals(R.SUCCESS, result.getCode());
        Map<?, ?> data = (Map<?, ?>) result.getData();
        assertEquals("token-1", data.get("access_token"));
        assertEquals(100L, data.get("tenant_id"));
        assertEquals(200L, data.get("membership_id"));
        assertEquals("tenant-100", data.get("tenant_name"));
        assertEquals(user.getAvailableTenants(), data.get("available_tenants"));
        verify(authAuditService).recordLoginSuccess(user);
    }

    @Test
    void loginAuditFailureDeletesIssuedToken()
    {
        LoginBody form = new LoginBody();
        form.setUsername("alice");
        form.setPassword("secret");
        when(sysLoginService.login("alice", "secret", null, null)).thenReturn(user);
        Map<String, Object> token = new LinkedHashMap<>();
        token.put("access_token", "token-1");
        when(tokenService.createToken(user)).thenReturn(token);
        doThrow(new ServiceException("审计写入失败", 503)).when(authAuditService)
                .recordLoginSuccess(user);

        assertThrows(ServiceException.class, () -> controller.login(form));

        verify(tokenService).delLoginUser("token-1");
    }

    @Test
    void switchTenantCreatesNewTokenAndDeletesOldToken()
    {
        TenantSwitchBody form = new TenantSwitchBody();
        form.setTenantId(101L);
        form.setMembershipId(201L);
        HttpServletRequest request = org.mockito.Mockito.mock(HttpServletRequest.class);
        when(request.getHeader("Authorization")).thenReturn("Bearer old-token");
        when(tokenService.getLoginUser(request)).thenReturn(user);
        org.mockito.Mockito.doAnswer(invocation -> {
            user.setTenantId(101L);
            user.setMembershipId(201L);
            return null;
        }).when(tenantSessionService).switchTenant(user, 101L, 201L);
        Map<String, Object> token = new LinkedHashMap<>();
        token.put("access_token", "new-token");
        when(tokenService.createToken(user)).thenReturn(token);

        R<?> result = controller.switchTenant(form, request);

        assertEquals(R.SUCCESS, result.getCode());
        Map<?, ?> data = (Map<?, ?>) result.getData();
        assertEquals("new-token", data.get("access_token"));
        assertEquals(101L, data.get("tenant_id"));
        assertEquals(201L, data.get("membership_id"));
        verify(tokenService).delLoginUser("old-token");
        verify(authAuditService).recordSwitchSuccess(100L, 200L, user);
    }

    @Test
    void switchAuditFailureDeletesNewTokenAndKeepsOldToken()
    {
        TenantSwitchBody form = new TenantSwitchBody();
        form.setTenantId(101L);
        form.setMembershipId(201L);
        HttpServletRequest request = org.mockito.Mockito.mock(HttpServletRequest.class);
        when(request.getHeader("Authorization")).thenReturn("Bearer old-token");
        when(tokenService.getLoginUser(request)).thenReturn(user);
        org.mockito.Mockito.doAnswer(invocation -> {
            user.setTenantId(101L);
            user.setMembershipId(201L);
            return null;
        }).when(tenantSessionService).switchTenant(user, 101L, 201L);
        Map<String, Object> token = new LinkedHashMap<>();
        token.put("access_token", "new-token");
        when(tokenService.createToken(user)).thenReturn(token);
        doThrow(new ServiceException("审计写入失败", 503)).when(authAuditService)
                .recordSwitchSuccess(100L, 200L, user);

        assertThrows(ServiceException.class, () -> controller.switchTenant(form, request));

        verify(tokenService).delLoginUser("new-token");
        verify(tokenService, never()).delLoginUser("old-token");
    }

    @Test
    void switchTenantRejectsMissingLoginSession()
    {
        HttpServletRequest request = org.mockito.Mockito.mock(HttpServletRequest.class);
        when(tokenService.getLoginUser(request)).thenReturn(null);

        R<?> result = controller.switchTenant(new TenantSwitchBody(), request);

        assertEquals(401, result.getCode());
        verifyNoInteractions(tenantSessionService);
        verify(tokenService, never()).createToken(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void switchTenantFailureKeepsOldToken()
    {
        TenantSwitchBody form = new TenantSwitchBody();
        form.setTenantId(101L);
        form.setMembershipId(201L);
        HttpServletRequest request = org.mockito.Mockito.mock(HttpServletRequest.class);
        when(request.getHeader("Authorization")).thenReturn("Bearer old-token");
        when(tokenService.getLoginUser(request)).thenReturn(user);
        doThrow(new ServiceException("目标租户或成员关系无效", 403))
                .when(tenantSessionService).switchTenant(eq(user), eq(101L), eq(201L));

        assertThrows(ServiceException.class, () -> controller.switchTenant(form, request));

        verify(tokenService, never()).delLoginUser("old-token");
        verify(tokenService, never()).createToken(user);
        verify(authAuditService).recordSwitchFailure(user, 101L, 201L, "目标租户或成员关系无效");
    }
}
