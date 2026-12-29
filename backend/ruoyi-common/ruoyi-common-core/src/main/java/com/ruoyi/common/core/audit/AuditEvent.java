package com.ruoyi.common.core.audit;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 内部审计写入事件。字段映射到 hotel_ops.ht_business_audit_log，membershipId、目标租户、原因和结果放在 detail 中。
 */
public class AuditEvent
{
    private Long tenantId;

    private Long merchantId;

    private Long storeId;

    private Long operatorId;

    private String operatorType;

    private String businessType;

    private String businessId;

    private String action;

    private String requestId;

    private String resultStatus;

    private Map<String, Object> detail = new LinkedHashMap<>();

    public Long getTenantId()
    {
        return tenantId;
    }

    public void setTenantId(Long tenantId)
    {
        this.tenantId = tenantId;
    }

    public Long getMerchantId()
    {
        return merchantId;
    }

    public void setMerchantId(Long merchantId)
    {
        this.merchantId = merchantId;
    }

    public Long getStoreId()
    {
        return storeId;
    }

    public void setStoreId(Long storeId)
    {
        this.storeId = storeId;
    }

    public Long getOperatorId()
    {
        return operatorId;
    }

    public void setOperatorId(Long operatorId)
    {
        this.operatorId = operatorId;
    }

    public String getOperatorType()
    {
        return operatorType;
    }

    public void setOperatorType(String operatorType)
    {
        this.operatorType = operatorType;
    }

    public String getBusinessType()
    {
        return businessType;
    }

    public void setBusinessType(String businessType)
    {
        this.businessType = businessType;
    }

    public String getBusinessId()
    {
        return businessId;
    }

    public void setBusinessId(String businessId)
    {
        this.businessId = businessId;
    }

    public String getAction()
    {
        return action;
    }

    public void setAction(String action)
    {
        this.action = action;
    }

    public String getRequestId()
    {
        return requestId;
    }

    public void setRequestId(String requestId)
    {
        this.requestId = requestId;
    }

    public String getResultStatus()
    {
        return resultStatus;
    }

    public void setResultStatus(String resultStatus)
    {
        this.resultStatus = resultStatus;
    }

    public Map<String, Object> getDetail()
    {
        return detail;
    }

    public void setDetail(Map<String, Object> detail)
    {
        this.detail = detail == null ? new LinkedHashMap<>() : detail;
    }
}
