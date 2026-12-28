package com.ruoyi.hotel.ops.service;

import java.util.Locale;
import java.util.Map;
import java.util.UUID;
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

    private static final String[] FORBIDDEN_KEYS = {
            "password", "passwd", "token", "secret", "privatekey", "authorization",
            "idcard", "idnumber", "phone", "mobile", "bankcard", "payment"
    };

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
        if (event.getRequestId().length() > 128)
        {
            throw new ServiceException("requestId 超长", HttpStatus.BAD_REQUEST);
        }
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
                String key = String.valueOf(entry.getKey()).toLowerCase(Locale.ROOT).replace("_", "");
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
