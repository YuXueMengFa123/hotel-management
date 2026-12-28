package com.ruoyi.common.core.tenant;

import java.time.Instant;
import java.util.Objects;
import java.util.function.Supplier;
import com.ruoyi.common.core.constant.SecurityConstants;
import feign.RequestInterceptor;
import feign.RequestTemplate;

/**
 * 将当前线程已验签的租户上下文重签为发往 Feign 目标的内部 JWS。
 *
 * <p>拦截器只使用 {@link TenantContextHolder} 中的可信上下文，不读取入站请求里的用户头。
 * 没有上下文时移除可能残留的内部头，不自动以用户身份调用下游；发送前始终覆盖旧上下文头。</p>
 */
public class HotelContextFeignInterceptor implements RequestInterceptor
{
    private final Supplier<HotelContextSigner> signerSupplier;

    public HotelContextFeignInterceptor(Supplier<HotelContextSigner> signerSupplier)
    {
        this.signerSupplier = Objects.requireNonNull(signerSupplier, "signerSupplier");
    }

    @Override
    public void apply(RequestTemplate requestTemplate)
    {
        requestTemplate.removeHeader(SecurityConstants.HOTEL_CONTEXT);
        TenantContext context = TenantContextHolder.get();
        if (context == null)
        {
            return;
        }

        HotelContextSigner signer = signerSupplier.get();
        if (signer == null)
        {
            throw new IllegalStateException("租户上下文签发器未配置，拒绝以可信上下文调用下游");
        }
        long now = Instant.now().getEpochSecond();
        if (context.expiresAt() <= now)
        {
            throw new IllegalStateException("租户上下文已过期，拒绝调用下游");
        }
        String audience = requestTemplate.feignTarget() == null ? null : requestTemplate.feignTarget().name();
        if (audience == null || audience.isBlank())
        {
            throw new IllegalStateException("Feign 目标为空，无法确定租户上下文 audience");
        }

        HotelContextClaims claims = HotelContextClaims.builder()
                .issuer(signer.getIssuer())
                .audience(audience)
                .origin(context.origin())
                .principalType(context.principalType())
                .tenantId(context.tenantId())
                .membershipId(context.membershipId())
                .userId(context.userId())
                .traceId(context.traceId())
                .scope(context.scope())
                .clientSource(context.clientSource())
                .issuedAt(now)
                .expiresAt(context.expiresAt())
                .build();
        requestTemplate.header(SecurityConstants.HOTEL_CONTEXT, signer.sign(claims));
    }
}
