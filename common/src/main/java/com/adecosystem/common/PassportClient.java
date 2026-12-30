package com.adecosystem.common;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestTemplate;

public class PassportClient {

    private final RestTemplate restTemplate;
    private final String baseUrl;
    private final String clientId;
    private final String clientSecret;

    public PassportClient(RestTemplate restTemplate, String baseUrl, String clientId, String clientSecret) {
        this.restTemplate = restTemplate;
        this.baseUrl = trimSlash(baseUrl);
        this.clientId = clientId;
        this.clientSecret = clientSecret;
    }

    public String authorizeUrl(String state) {
        return baseUrl + "/authorize?client=" + encode(clientId) + "&state=" + encode(state);
    }

    @SuppressWarnings("unchecked")
    public SsoUser verify(String code) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("code", code);
        body.put("client", clientId);
        body.put("secret", clientSecret);
        try {
            ResponseEntity<Map> response = restTemplate.postForEntity(baseUrl + "/api/ticket/verify", jsonEntity(body), Map.class);
            Map<String, Object> data = response.getBody();
            if (data == null || data.get("error") != null) {
                throw new ApiException("登录票据校验失败：" + (data == null ? "无响应" : data.get("error")));
            }
            return new SsoUser(str(data.get("uid")), str(data.get("nickname")), str(data.get("avatarUrl")));
        } catch (HttpStatusCodeException ex) {
            throw new ApiException("登录票据校验失败，请重新登录");
        } catch (ApiException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new ApiException(503, "统一账号中心暂不可用，请稍后重试");
        }
    }

    public void logout() {
        // The browser is redirected to Passport's logout page; this method is reserved for future use.
    }

    private HttpEntity<Map<String, Object>> jsonEntity(Map<String, Object> body) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        return new HttpEntity<>(body, headers);
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private static String trimSlash(String value) {
        return value.endsWith("/") ? value.substring(0, value.length() - 1) : value;
    }

    private static String str(Object value) {
        return value == null ? null : String.valueOf(value);
    }
}
