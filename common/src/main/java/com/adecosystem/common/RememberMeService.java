package com.adecosystem.common;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import javax.servlet.http.Cookie;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

public class RememberMeService {

    private final String cookieName;
    private final String secret;
    private final int days;

    public RememberMeService(String cookieName, String secret, int days) {
        this.cookieName = cookieName;
        this.secret = secret;
        this.days = days;
    }

    public void issue(HttpServletResponse response, String phone) {
        long expiry = System.currentTimeMillis() / 1000L + days * 24L * 60L * 60L;
        String payload = phone + "|" + expiry;
        String token = encode(payload.getBytes(StandardCharsets.UTF_8)) + "." + encode(sign(payload).getBytes(StandardCharsets.UTF_8));
        Cookie cookie = new Cookie(cookieName, token);
        cookie.setPath("/");
        cookie.setHttpOnly(true);
        cookie.setMaxAge(days * 24 * 60 * 60);
        response.addCookie(cookie);
    }

    public String resolve(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        for (Cookie cookie : cookies) {
            if (!cookieName.equals(cookie.getName())) {
                continue;
            }
            try {
                String value = cookie.getValue();
                int dot = value.indexOf('.');
                if (dot <= 0) {
                    return null;
                }
                String payload = new String(Base64.getUrlDecoder().decode(value.substring(0, dot)), StandardCharsets.UTF_8);
                String signature = new String(Base64.getUrlDecoder().decode(value.substring(dot + 1)), StandardCharsets.UTF_8);
                if (!MessageDigest.isEqual(sign(payload).getBytes(StandardCharsets.UTF_8), signature.getBytes(StandardCharsets.UTF_8))) {
                    return null;
                }
                int sep = payload.lastIndexOf('|');
                if (sep <= 0) {
                    return null;
                }
                long expiry = Long.parseLong(payload.substring(sep + 1));
                if (expiry < System.currentTimeMillis() / 1000L) {
                    return null;
                }
                return payload.substring(0, sep);
            } catch (Exception ex) {
                return null;
            }
        }
        return null;
    }

    public void clear(HttpServletResponse response) {
        Cookie cookie = new Cookie(cookieName, "");
        cookie.setPath("/");
        cookie.setHttpOnly(true);
        cookie.setMaxAge(0);
        response.addCookie(cookie);
    }

    private String sign(String payload) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return encode(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalStateException("无法生成会话签名", ex);
        }
    }

    private static String encode(byte[] bytes) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
