package com.ruoyi.hotel.ops.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.common.core.audit.AuditEvent;
import com.ruoyi.common.core.exception.ServiceException;

class AuditServiceTest
{
    private JdbcTemplate jdbcTemplate;
    private AuditService auditService;

    @BeforeEach
    void setUp()
    {
        jdbcTemplate = mock(JdbcTemplate.class);
        auditService = new AuditService(jdbcTemplate, new ObjectMapper());
    }

    @Test
    void recordsValidEventWithExpectedColumns()
    {
        AuditEvent event = event();
        event.setDetail(new LinkedHashMap<>(Map.of("username", "admin")));

        Long id = auditService.record(event);

        assertNotNull(id);
        ArgumentCaptor<Object[]> args = ArgumentCaptor.forClass(Object[].class);
        verify(jdbcTemplate).update(anyString(), args.capture());
        Object[] values = args.getValue();
        assertEquals(1001L, values[1]);
        assertEquals(1L, values[4]);
        assertEquals("USER", values[5]);
        assertEquals("AUTH_LOGIN", values[6]);
        assertEquals("1", values[7]);
        assertEquals("LOGIN", values[8]);
        assertEquals("req-1", values[9]);
        assertEquals("SUCCESS", values[10]);
        assertEquals("{\"username\":\"admin\"}", values[11]);
    }

    @Test
    void acceptsNullTenantAndOperatorOnlyWithReasons()
    {
        AuditEvent event = event();
        event.setTenantId(null);
        event.setOperatorId(null);
        event.setOperatorType("ANONYMOUS");
        event.setResultStatus("FAILURE");
        event.setDetail(new LinkedHashMap<>(Map.of(
                "loginName", "admin",
                "tenantIdReason", "登录失败，请求租户不可信",
                "operatorIdReason", "认证前无法确定操作者")));

        assertNotNull(auditService.record(event));
    }

    @Test
    void rejectsMissingReasonsForNullTenantOrOperator()
    {
        AuditEvent noTenantReason = event();
        noTenantReason.setTenantId(null);
        noTenantReason.setDetail(new LinkedHashMap<>(Map.of("username", "admin")));
        assertServiceException(noTenantReason, "tenantId 为空时必须填写原因");

        AuditEvent noOperatorReason = event();
        noOperatorReason.setOperatorId(null);
        noOperatorReason.setDetail(new LinkedHashMap<>(Map.of("username", "admin")));
        assertServiceException(noOperatorReason, "operatorId 为空时必须填写原因");
    }

    @Test
    void rejectsInvalidEnumerationsAndOverlongFields()
    {
        AuditEvent invalidOperator = event();
        invalidOperator.setOperatorType("ROBOT");
        assertServiceException(invalidOperator, "operatorType 取值非法");

        AuditEvent invalidBusiness = event();
        invalidBusiness.setBusinessType("UNKNOWN_EVENT");
        assertServiceException(invalidBusiness, "businessType 取值非法");

        AuditEvent invalidAction = event();
        invalidAction.setAction("DELETE");
        assertServiceException(invalidAction, "action 取值非法");

        AuditEvent invalidResult = event();
        invalidResult.setResultStatus("OK");
        assertServiceException(invalidResult, "resultStatus 取值非法");

        AuditEvent longRequestId = event();
        longRequestId.setRequestId("r".repeat(129));
        assertServiceException(longRequestId, "requestId 超长");
    }

    @Test
    void rejectsSensitiveKeysAndStringValuesIncludingNestedLists()
    {
        AuditEvent forbiddenKey = event();
        forbiddenKey.setDetail(new LinkedHashMap<>(Map.of("credit-card", "x")));
        assertServiceException(forbiddenKey, "审计详情禁止记录敏感字段");

        AuditEvent phoneValue = event();
        phoneValue.setDetail(new LinkedHashMap<>(Map.of("reason", "手机号13800138000")));
        assertServiceException(phoneValue, "审计详情禁止记录敏感信息");

        AuditEvent secretAssignment = event();
        secretAssignment.setDetail(new LinkedHashMap<>(Map.of("reason", "password=abc")));
        assertServiceException(secretAssignment, "审计详情禁止记录敏感信息");

        AuditEvent nested = event();
        nested.setDetail(new LinkedHashMap<>(Map.of("items", List.of(Map.of("note", "身份证110101199001011234")))));
        assertServiceException(nested, "审计详情禁止记录敏感信息");
    }

    @Test
    void invalidEventsNeverReachJdbc()
    {
        AuditEvent invalid = event();
        invalid.setAction("DELETE");
        assertThrows(ServiceException.class, () -> auditService.record(invalid));
        verifyNoInteractions(jdbcTemplate);
    }

    private static AuditEvent event()
    {
        AuditEvent event = new AuditEvent();
        event.setTenantId(1001L);
        event.setOperatorId(1L);
        event.setOperatorType("USER");
        event.setBusinessType("AUTH_LOGIN");
        event.setBusinessId("1");
        event.setAction("LOGIN");
        event.setRequestId("req-1");
        event.setResultStatus("SUCCESS");
        event.setDetail(new LinkedHashMap<>(Map.of("username", "admin")));
        return event;
    }

    private void assertServiceException(AuditEvent event, String message)
    {
        ServiceException ex = assertThrows(ServiceException.class, () -> auditService.record(event));
        assertEquals(message, ex.getMessage());
    }
}
