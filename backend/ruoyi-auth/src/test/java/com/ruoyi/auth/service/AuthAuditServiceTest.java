package com.ruoyi.auth.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.ruoyi.common.core.audit.AuditEvent;
import com.ruoyi.common.core.audit.HotelAuditClient;
import com.ruoyi.common.core.exception.ServiceException;
import com.ruoyi.system.api.model.LoginUser;

class AuthAuditServiceTest
{
    private HotelAuditClient auditClient;
    private AuthAuditService auditService;

    @BeforeEach
    void setUp()
    {
        auditClient = mock(HotelAuditClient.class);
        auditService = new AuthAuditService(auditClient);
    }

    @Test
    void loginSuccessRecordsUserAndTenant()
    {
        auditService.recordLoginSuccess(user());

        AuditEvent event = capture();
        assertEquals(1001L, event.getTenantId());
        assertEquals(1L, event.getOperatorId());
        assertEquals("USER", event.getOperatorType());
        assertEquals("AUTH_LOGIN", event.getBusinessType());
        assertEquals("LOGIN", event.getAction());
        assertEquals("1", event.getBusinessId());
        assertEquals("SUCCESS", event.getResultStatus());
        assertNotNull(event.getRequestId());
        assertEquals("admin", event.getDetail().get("username"));
        assertEquals(2001L, event.getDetail().get("membershipId"));
        assertFalse(event.getDetail().containsKey("tenantIdReason"));
    }

    @Test
    void loginSuccessWithoutTenantExplainsMissingTenant()
    {
        LoginUser user = user();
        user.setTenantId(null);
        user.setMembershipId(null);

        auditService.recordLoginSuccess(user);

        AuditEvent event = capture();
        assertNull(event.getTenantId());
        assertNotNull(event.getDetail().get("tenantIdReason"));
        assertFalse(event.getDetail().containsKey("operatorIdReason"));
    }

    @Test
    void loginFailureNeverTrustsRequestedTenantOrMembership()
    {
        auditService.recordLoginFailure("admin", 9999L, 9999L, "用户不存在/密码错误");

        AuditEvent event = capture();
        assertNull(event.getTenantId());
        assertNull(event.getOperatorId());
        assertNull(event.getBusinessId());
        assertEquals("ANONYMOUS", event.getOperatorType());
        assertEquals("AUTH_LOGIN", event.getBusinessType());
        assertEquals("FAILURE", event.getResultStatus());
        assertNotNull(event.getRequestId());
        Map<String, Object> detail = event.getDetail();
        assertEquals(9999L, detail.get("requestedTenantId"));
        assertEquals(9999L, detail.get("requestedMembershipId"));
        assertEquals("用户不存在/密码错误", detail.get("reason"));
        assertTrue(String.valueOf(detail.get("tenantIdReason")).contains("未经认证"));
        assertTrue(String.valueOf(detail.get("operatorIdReason")).contains("认证前"));
    }

    @Test
    void switchSuccessRecordsTargetContextAndPreviousContextInDetail()
    {
        auditService.recordSwitchSuccess(1001L, 2001L, user());

        AuditEvent event = capture();
        assertEquals(1001L, event.getTenantId());
        assertEquals(1L, event.getOperatorId());
        assertEquals("USER", event.getOperatorType());
        assertEquals("AUTH_TENANT_SWITCH", event.getBusinessType());
        assertEquals("SWITCH", event.getAction());
        assertEquals("1001", event.getBusinessId());
        assertEquals("SUCCESS", event.getResultStatus());
        assertEquals(1001L, event.getDetail().get("previousTenantId"));
        assertEquals(2001L, event.getDetail().get("previousMembershipId"));
        assertEquals(1001L, event.getDetail().get("targetTenantId"));
        assertEquals(2001L, event.getDetail().get("targetMembershipId"));
    }

    @Test
    void switchFailureKeepsTrustedCurrentTenantAndRecordsTargetReason()
    {
        auditService.recordSwitchFailure(user(), 9999L, 9999L, "目标租户或成员关系无效");

        AuditEvent event = capture();
        assertEquals(1001L, event.getTenantId());
        assertEquals(1L, event.getOperatorId());
        assertEquals("USER", event.getOperatorType());
        assertEquals("AUTH_TENANT_SWITCH", event.getBusinessType());
        assertEquals("SWITCH", event.getAction());
        assertEquals("9999", event.getBusinessId());
        assertEquals("REJECTED", event.getResultStatus());
        Map<String, Object> detail = event.getDetail();
        assertEquals(1001L, detail.get("currentTenantId"));
        assertEquals(9999L, detail.get("targetTenantId"));
        assertEquals("目标租户或成员关系无效", detail.get("reason"));
    }

    @Test
    void switchFailureWithoutCurrentUserExplainsNullTenantAndOperator()
    {
        auditService.recordSwitchFailure(null, null, null, "未登录");

        AuditEvent event = capture();
        assertNull(event.getTenantId());
        assertNull(event.getOperatorId());
        assertNotNull(event.getDetail().get("tenantIdReason"));
        assertNotNull(event.getDetail().get("operatorIdReason"));
    }

    @Test
    void auditClientFailureIsPropagatedToFailClosedCaller()
    {
        doThrow(new ServiceException("审计写入失败", 503)).when(auditClient).record(any(AuditEvent.class));

        ServiceException ex = assertThrows(ServiceException.class, () -> auditService.recordLoginSuccess(user()));
        assertEquals(503, ex.getCode());
        assertEquals("审计写入失败", ex.getMessage());
        verify(auditClient).record(any(AuditEvent.class));
    }

    private AuditEvent capture()
    {
        ArgumentCaptor<AuditEvent> captor = ArgumentCaptor.forClass(AuditEvent.class);
        verify(auditClient).record(captor.capture());
        return captor.getValue();
    }

    private static LoginUser user()
    {
        LoginUser user = new LoginUser();
        user.setUserid(1L);
        user.setUsername("admin");
        user.setTenantId(1001L);
        user.setMembershipId(2001L);
        return user;
    }
}
