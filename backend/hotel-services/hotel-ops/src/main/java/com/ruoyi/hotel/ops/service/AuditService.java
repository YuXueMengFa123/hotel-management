package com.ruoyi.hotel.ops.service;

import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruoyi.common.core.audit.AuditEvent;
import com.ruoyi.common.core.constant.HttpStatus;
import com.ruoyi.common.core.exception.ServiceException;

/**
 * 审计落库服务。空租户或空操作人必须带原因；detail 不得包含敏感凭据。
 */
@Service
public class AuditService
{
    private static final String INSERT_SQL = """
            INSERT INTO ht_business_audit_log
                (id, tenant_id, merchant_id, store_id, operator_id, operator_type, business_type,
                 business_id, action, request_id, result_status, detail_json)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """;

    private static final Set<String> OPERATOR_TYPES = Set.of("USER", "SERVICE", "ANONYMOUS");

    private static final Set<String> BUSINESS_TYPES = Set.of(
            "AUTH_LOGIN", "AUTH_TENANT_SWITCH", "MEMBERSHIP_STATUS_CHANGED", "MEMBERSHIP_ROLE_GRANTED",
            "MEMBERSHIP_ROLE_REVOKED", "TENANT_STATUS_CHANGED", "PLATFORM_CROSS_TENANT", "ACCESS_DENIED");

    private static final Set<String> ACTIONS = Set.of("LOGIN", "SWITCH", "GRANT", "REVOKE", "STATUS_CHANGE", "READ",
            "ACCESS");

    private static final Set<String> RESULT_STATUSES = Set.of("SUCCESS", "FAILURE", "REJECTED", "DENIED");

    private static final String[] FORBIDDEN_KEYS = {
            "password", "passwd", "pwd", "token", "secret", "privatekey", "authorization",
            "idcard", "idnumber", "phone", "mobile", "bankcard", "payment", "creditcard", "cvv",
            "cookie", "session", "jwt", "credential", "accesskey"
    };

    private static final Pattern SECRET_ASSIGNMENT = Pattern.compile(
            "(?i)(password|passwd|pwd|token|secret|authorization|creditcard|cvv)\\s*[=:]");

    private static final Pattern MOBILE = Pattern.compile("(?<!\\d)1[3-9]\\d{9}(?!\\d)");

    private static final Pattern ID_NUMBER = Pattern.compile("(?<!\\d)\\d{17}[\\dXx](?!\\d)");

    private static final Pattern CARD_NUMBER = Pattern.compile("(?<!\\d)(?:\\d[ -]?){13,19}(?!\\d)");

    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    public AuditService(JdbcTemplate jdbcTemplate, ObjectMapper objectMapper)
    {
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
    }

    public Long record(AuditEvent event)
    {
        validate(event);
        String detailJson;
        try
        {
            detailJson = objectMapper.writeValueAsString(event.getDetail() == null ? Map.of() : event.getDetail());
        }
        catch (JsonProcessingException e)
        {
            throw new ServiceException("审计详情序列化失败", HttpStatus.ERROR);
        }
        long id = UUID.randomUUID().getMostSignificantBits() & Long.MAX_VALUE;
        jdbcTemplate.update(INSERT_SQL, id, event.getTenantId(), event.getMerchantId(), event.getStoreId(),
                event.getOperatorId(), event.getOperatorType(), event.getBusinessType(), event.getBusinessId(),
                event.getAction(), event.getRequestId(), event.getResultStatus(), detailJson);
        return id;
    }

    private void validate(AuditEvent event)
    {
        if (event == null)
        {
            throw new ServiceException("审计事件不能为空", HttpStatus.BAD_REQUEST);
        }
        requireText(event.getOperatorType(), "operatorType");
        requireText(event.getBusinessType(), "businessType");
        requireText(event.getAction(), "action");
        requireText(event.getResultStatus(), "resultStatus");
        requireText(event.getRequestId(), "requestId");
        requireEnum(event.getOperatorType(), "operatorType", OPERATOR_TYPES, 24);
        requireEnum(event.getBusinessType(), "businessType", BUSINESS_TYPES, 64);
        requireEnum(event.getAction(), "action", ACTIONS, 64);
        requireEnum(event.getResultStatus(), "resultStatus", RESULT_STATUSES, 24);
        requireMaxLength(event.getBusinessId(), "businessId", 64);
        requireMaxLength(event.getRequestId(), "requestId", 128);
        if (event.getTenantId() == null && !hasText(event.getDetail(), "tenantIdReason"))
        {
            throw new ServiceException("tenantId 为空时必须填写原因", HttpStatus.BAD_REQUEST);
        }
        if (event.getOperatorId() == null && !hasText(event.getDetail(), "operatorIdReason"))
        {
            throw new ServiceException("operatorId 为空时必须填写原因", HttpStatus.BAD_REQUEST);
        }
        validateDetail(event.getDetail());
    }

    private void validateDetail(Object value)
    {
        if (value instanceof Map<?, ?> map)
        {
            for (Map.Entry<?, ?> entry : map.entrySet())
            {
                String key = String.valueOf(entry.getKey()).toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
                for (String forbidden : FORBIDDEN_KEYS)
                {
                    if (key.contains(forbidden))
                    {
                        throw new ServiceException("审计详情禁止记录敏感字段", HttpStatus.BAD_REQUEST);
                    }
                }
                validateDetail(entry.getValue());
            }
        }
        else if (value instanceof Iterable<?> iterable)
        {
            for (Object item : iterable)
            {
                validateDetail(item);
            }
        }
        else if (value != null)
        {
            validateSensitiveValue(String.valueOf(value));
        }
    }

    private void validateSensitiveValue(String value)
    {
        if (SECRET_ASSIGNMENT.matcher(value).find() || MOBILE.matcher(value).find()
                || ID_NUMBER.matcher(value).find() || CARD_NUMBER.matcher(value).find())
        {
            throw new ServiceException("审计详情禁止记录敏感信息", HttpStatus.BAD_REQUEST);
        }
    }

    private static void requireEnum(String value, String name, Set<String> allowed, int maxLength)
    {
        if (!allowed.contains(value))
        {
            throw new ServiceException(name + " 取值非法", HttpStatus.BAD_REQUEST);
        }
        if (value.length() > maxLength)
        {
            throw new ServiceException(name + " 超长", HttpStatus.BAD_REQUEST);
        }
    }

    private static void requireMaxLength(String value, String name, int maxLength)
    {
        if (value != null && value.length() > maxLength)
        {
            throw new ServiceException(name + " 超长", HttpStatus.BAD_REQUEST);
        }
    }

    private static boolean hasText(Map<String, Object> detail, String key)
    {
        Object value = detail == null ? null : detail.get(key);
        return value != null && !String.valueOf(value).isBlank();
    }

    private static void requireText(String value, String name)
    {
        if (value == null || value.isBlank())
        {
            throw new ServiceException(name + " 不能为空", HttpStatus.BAD_REQUEST);
        }
    }
}
