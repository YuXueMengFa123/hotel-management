package com.ruoyi.common.core.tenant;

import java.security.PublicKey;
import java.util.Objects;

/**
 * 内部上下文验签公钥条目。
 */
public record HotelContextKey(String keyId, String issuer, PublicKey publicKey)
{
    public HotelContextKey
    {
        Objects.requireNonNull(keyId, "keyId");
        Objects.requireNonNull(issuer, "issuer");
        Objects.requireNonNull(publicKey, "publicKey");
    }
}
