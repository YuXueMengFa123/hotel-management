package com.ruoyi.common.core.audit;

import java.time.Instant;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import com.ruoyi.common.core.constant.SecurityConstants;
import com.ruoyi.common.core.domain.R;
import com.ruoyi.common.core.exception.ServiceException;
import com.ruoyi.common.core.tenant.HotelContextClaims;
import com.ruoyi.common.core.tenant.HotelContextSigner;
import com.ruoyi.common.core.tenant.PrincipalType;

/**
 * 同步内部审计客户端。写入失败向上抛出，由调用方执行失败即拒绝。
 */
public class HotelAuditClient
{
    private static final String AUDIT_AUDIENCE = "hotel-ops";

    private final String url;

    private final HotelContextSigner signer;

    private final RestClient restClient;

    public HotelAuditClient(String url, HotelContextSigner signer)
    {
        this.url = url;
        this.signer = signer;
        this.restClient = RestClient.builder().build();
    }

    public Long record(AuditEvent event)
    {
        if (signer == null)
        {
            throw new ServiceException("审计签名器未配置", 503);
        }
        if (url == null || url.isBlank())
        {
            throw new ServiceException("审计写入地址未配置", 503);
        }
        if (event.getRequestId() == null || event.getRequestId().isBlank())
        {
            throw new ServiceException("审计 traceId 不能为空", 400);
        }
        long issuedAt = Instant.now().getEpochSecond();
        HotelContextClaims claims = HotelContextClaims.builder()
                .version(1)
                .issuer(signer.getIssuer())
                .audience(AUDIT_AUDIENCE)
                .origin(signer.getIssuer())
                .principalType(PrincipalType.SERVICE)
                .userId(event.getOperatorId() == null ? 0L : event.getOperatorId())
                .traceId(event.getRequestId())
                .clientSource("INTERNAL")
                .issuedAt(issuedAt)
                .expiresAt(issuedAt + 60)
                .build();
        String context = signer.sign(claims);
        try
        {
            R<?> response = restClient.post()
                    .uri(url)
                    .header(SecurityConstants.HOTEL_CONTEXT, context)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(event)
                    .retrieve()
                    .body(R.class);
            if (response == null || response.getCode() != R.SUCCESS)
            {
                throw new ServiceException("审计写入失败", 503);
            }
            Object data = response.getData();
            return data instanceof Number number ? number.longValue() : null;
        }
        catch (ServiceException e)
        {
            throw e;
        }
        catch (RuntimeException e)
        {
            throw new ServiceException("审计写入失败", 503);
        }
    }
}
