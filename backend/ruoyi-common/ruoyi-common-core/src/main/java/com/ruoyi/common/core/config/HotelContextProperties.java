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

    private Downstream downstream = new Downstream();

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

    public Downstream getDownstream()
    {
        return downstream;
    }

    public void setDownstream(Downstream downstream)
    {
        this.downstream = downstream == null ? new Downstream() : downstream;
    }

    /**
     * 酒店服务下游入口的统一上下文验签过滤配置。
     */
    public static class Downstream
    {
        private boolean enabled;

        private List<String> publicPaths = new ArrayList<>(
                List.of("/actuator/**", "/health", "/error", "/favicon.ico"));

        public boolean isEnabled()
        {
            return enabled;
        }

        public void setEnabled(boolean enabled)
        {
            this.enabled = enabled;
        }

        public List<String> getPublicPaths()
        {
            return publicPaths;
        }

        public void setPublicPaths(List<String> publicPaths)
        {
            this.publicPaths = publicPaths == null ? new ArrayList<>() : publicPaths;
        }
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
