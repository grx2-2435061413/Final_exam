package com.adecosystem.common;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestTemplate;

public class AdHubClient {

    private final RestTemplate restTemplate;
    private final String baseUrl;
    private final String appId;
    private final String appSecret;

    public AdHubClient(RestTemplate restTemplate, String baseUrl, String appId, String appSecret) {
        this.restTemplate = restTemplate;
        this.baseUrl = trimSlash(baseUrl);
        this.appId = appId;
        this.appSecret = appSecret;
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> syncSlot(Map<String, Object> slot) {
        return post("/openapi/slots/sync", slot);
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> behaviorEvent(Map<String, Object> event) {
        return post("/openapi/behavior/events", event);
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> requestAd(String uid, String slotId, String requestId, String contextCategory) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("request_id", requestId);
        body.put("uid", uid);
        body.put("slot_id", slotId);
        if (contextCategory != null && !contextCategory.isBlank()) {
            body.put("context_category", contextCategory);
        }
        Map<String, Object> data = post("/openapi/ads/request", body);
        return data;
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> reportEvent(Map<String, Object> event) {
        return post("/openapi/ads/events", event);
    }

    public Map<String, Object> memberAds() {
        return get("/openapi/member/ads");
    }

    public Map<String, Object> memberCreateAd(Map<String, Object> body) {
        return post("/openapi/member/ads", body);
    }

    public Map<String, Object> memberUpdateAd(String adId, Map<String, Object> body) {
        return put("/openapi/member/ads/" + adId, body);
    }

    public Map<String, Object> memberSubmitAd(String adId) {
        return post("/openapi/member/ads/" + adId + "/submit", Map.of());
    }

    public Map<String, Object> memberPauseAd(String adId, boolean paused) {
        return post("/openapi/member/ads/" + adId + "/pause", Map.of("paused", paused));
    }

    public Map<String, Object> memberStats() {
        return get("/openapi/member/stats");
    }

    public Map<String, Object> mediaStats() {
        return get("/openapi/media/stats");
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> get(String path) {
        try {
            ResponseEntity<Map> response = restTemplate.exchange(baseUrl + path, HttpMethod.GET,
                    new HttpEntity<>(headers()), Map.class);
            return unwrap(response.getBody());
        } catch (HttpStatusCodeException ex) {
            throw new ApiException("调用广告平台失败：" + ex.getResponseBodyAsString());
        } catch (Exception ex) {
            throw new ApiException(503, "广告平台暂不可用，请稍后重试");
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> put(String path, Map<String, Object> body) {
        try {
            ResponseEntity<Map> response = restTemplate.exchange(baseUrl + path, HttpMethod.PUT,
                    new HttpEntity<>(body, headers()), Map.class);
            return unwrap(response.getBody());
        } catch (HttpStatusCodeException ex) {
            throw new ApiException("调用广告平台失败：" + ex.getResponseBodyAsString());
        } catch (Exception ex) {
            throw new ApiException(503, "广告平台暂不可用，请稍后重试");
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> post(String path, Map<String, Object> body) {
        try {
            ResponseEntity<Map> response = restTemplate.postForEntity(baseUrl + path, new HttpEntity<>(body, headers()), Map.class);
            return unwrap(response.getBody());
        } catch (HttpStatusCodeException ex) {
            throw new ApiException("调用广告平台失败：" + ex.getResponseBodyAsString());
        } catch (Exception ex) {
            throw new ApiException(503, "广告平台暂不可用，请稍后重试");
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> unwrap(Map body) {
        if (body == null) {
            return new LinkedHashMap<>();
        }
        Object code = body.get("code");
        if (code != null && !"0".equals(String.valueOf(code))) {
            throw new ApiException(400, String.valueOf(body.getOrDefault("message", "广告平台返回错误")));
        }
        Object data = body.get("data");
        if (data instanceof Map) {
            return (Map<String, Object>) data;
        }
        return body;
    }

    private HttpHeaders headers() {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("X-App-Id", appId);
        headers.set("X-App-Secret", appSecret);
        return headers;
    }

    private static String trimSlash(String value) {
        return value.endsWith("/") ? value.substring(0, value.length() - 1) : value;
    }
}
