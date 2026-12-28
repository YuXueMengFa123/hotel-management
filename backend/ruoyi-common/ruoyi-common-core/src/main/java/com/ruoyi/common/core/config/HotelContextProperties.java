package com.ruoyi.common.core.config;

import java.util.ArrayList;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 内部酒店上下文 Ed25519 签发与验签配置。
 */
@ConfigurationProperties(prefix = "hotel.context")
public class HotelContextProperties
{
    private String issuer;

    private String keyId;

    private String privateKey;

    private List<String> allowedIssuers = new ArrayList<>();

    private List<TrustedKey> trustedKeys = new ArrayList<>();

    public String getIssuer()
    {
        return issuer;
    }

    public void setIssuer(String issuer)
    {
        this.issuer = issuer;
    }

    public String getKeyId()
    {
        return keyId;
    }

    public void setKeyId(String keyId)
    {
        this.keyId = keyId;
    }

    public String getPrivateKey()
    {
        return privateKey;
    }

    public void setPrivateKey(String privateKey)
    {
        this.privateKey = privateKey;
    }

    public List<String> getAllowedIssuers()
    {
        return allowedIssuers;
    }

    public void setAllowedIssuers(List<String> allowedIssuers)
    {
        this.allowedIssuers = allowedIssuers == null ? new ArrayList<>() : allowedIssuers;
    }

    public List<TrustedKey> getTrustedKeys()
    {
        return trustedKeys;
    }

    public void setTrustedKeys(List<TrustedKey> trustedKeys)
    {
        this.trustedKeys = trustedKeys == null ? new ArrayList<>() : trustedKeys;
    }

    public static class TrustedKey
    {
        private String keyId;

        private String issuer;

        private String publicKey;

        public String getKeyId()
        {
            return keyId;
        }

        public void setKeyId(String keyId)
        {
            this.keyId = keyId;
        }

        public String getIssuer()
        {
            return issuer;
        }

        public void setIssuer(String issuer)
        {
            this.issuer = issuer;
        }

        public String getPublicKey()
        {
            return publicKey;
        }

        public void setPublicKey(String publicKey)
        {
            this.publicKey = publicKey;
        }
    }
}
