package com.adecosystem.common;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * 媒体广告点击后，把当前手机号一次性带到电商落地页的签名令牌。
 * 这是签约的跨站广告跳转凭据，不是统一账号中心。
 */
public final class AdLandingToken {

    private AdLandingToken() {
    }

    public record Landing(String phone, String path, long expiresAt) {
    }

    public static String issue(String phone, String path, String secret, long ttlSeconds) {
        long expiresAt = System.currentTimeMillis() / 1000L + ttlSeconds;
        String payload = phone + "|" + path + "|" + expiresAt;
        return encode(payload.getBytes(StandardCharsets.UTF_8)) + "." + encode(sign(payload, secret).getBytes(StandardCharsets.UTF_8));
    }

    public static Landing verify(String token, String secret) {
        try {
            int dot = token == null ? -1 : token.indexOf('.');
            if (dot <= 0) {
                throw new ApiException(400, "广告跳转凭据无效");
            }
            String payload = new String(Base64.getUrlDecoder().decode(token.substring(0, dot)), StandardCharsets.UTF_8);
            String signature = new String(Base64.getUrlDecoder().decode(token.substring(dot + 1)), StandardCharsets.UTF_8);
            String expected = sign(payload, secret);
            if (!MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8), signature.getBytes(StandardCharsets.UTF_8))) {
                throw new ApiException(400, "广告跳转凭据无效");
            }
            String[] parts = payload.split("\\|", 3);
            if (parts.length != 3) {
                throw new ApiException(400, "广告跳转凭据无效");
            }
            long expiresAt = Long.parseLong(parts[2]);
            if (expiresAt < System.currentTimeMillis() / 1000L) {
                throw new ApiException(400, "广告跳转已过期，请重新点击广告");
            }
            return new Landing(parts[0], parts[1], expiresAt);
        } catch (ApiException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new ApiException(400, "广告跳转凭据无效");
        }
    }

    private static String sign(String payload, String secret) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return encode(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalStateException("无法生成广告跳转签名", ex);
        }
    }

    private static String encode(byte[] bytes) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
