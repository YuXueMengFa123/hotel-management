package com.ruoyi.common.core.tenant;

import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

/**
 * 解析部署环境提供的 Ed25519 PEM/Base64 密钥。
 */
public final class HotelContextKeyFactory
{
    private HotelContextKeyFactory()
    {
    }

    public static PrivateKey privateKey(String encoded)
    {
        try
        {
            return KeyFactory.getInstance("Ed25519")
                    .generatePrivate(new PKCS8EncodedKeySpec(decode(encoded, "private key")));
        }
        catch (Exception e)
        {
            throw new IllegalArgumentException("Invalid Ed25519 private key", e);
        }
    }

    public static PublicKey publicKey(String encoded)
    {
        try
        {
            return KeyFactory.getInstance("Ed25519")
                    .generatePublic(new X509EncodedKeySpec(decode(encoded, "public key")));
        }
        catch (Exception e)
        {
            throw new IllegalArgumentException("Invalid Ed25519 public key", e);
        }
    }

    private static byte[] decode(String encoded, String name)
    {
        if (encoded == null || encoded.isBlank())
        {
            throw new IllegalArgumentException("Ed25519 " + name + " is missing");
        }
        String normalized = encoded
                .replace("-----BEGIN PRIVATE KEY-----", "")
                .replace("-----END PRIVATE KEY-----", "")
                .replace("-----BEGIN PUBLIC KEY-----", "")
                .replace("-----END PUBLIC KEY-----", "")
                .replaceAll("\\s", "");
        try
        {
            return Base64.getDecoder().decode(normalized);
        }
        catch (IllegalArgumentException e)
        {
            throw new IllegalArgumentException("Ed25519 " + name + " is not valid base64", e);
        }
    }
}
