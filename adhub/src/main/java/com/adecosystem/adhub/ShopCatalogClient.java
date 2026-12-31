package com.adecosystem.adhub;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

import com.adecosystem.common.ApiException;

/**
 * 投放商创建广告时按商品名称搜索，代理到简购商城的开放商品目录接口。
 */
@Component
public class ShopCatalogClient {

    private final RestTemplate restTemplate = new RestTemplate();
    private final String baseUrl;
    private final String appId;
    private final String appSecret;

    public ShopCatalogClient(@Value("${app.shop.base-url}") String baseUrl,
                             @Value("${app.shop.app-id:shop-app}") String appId,
                             @Value("${app.shop.app-secret:shop-secret}") String appSecret) {
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.appId = appId;
        this.appSecret = appSecret;
    }

    @SuppressWarnings("unchecked")
    public List<Map<String, Object>> search(String keyword) {
        try {
            URI uri = UriComponentsBuilder.fromHttpUrl(baseUrl + "/api/open/catalog/products")
                    .queryParam("keyword", keyword == null ? "" : keyword)
                    .build().encode().toUri();
            HttpHeaders headers = new HttpHeaders();
            headers.setAccept(List.of(MediaType.APPLICATION_JSON));
            headers.set("X-App-Id", appId);
            headers.set("X-App-Secret", appSecret);
            ResponseEntity<Object> response = restTemplate.exchange(uri, HttpMethod.GET, new HttpEntity<>(headers), Object.class);
            Object body = response.getBody();
            if (body instanceof List) {
                return (List<Map<String, Object>>) body;
            }
            if (body instanceof Map) {
                Object data = ((Map<String, Object>) body).get("data");
                if (data instanceof List) {
                    return (List<Map<String, Object>>) data;
                }
            }
            return new ArrayList<>();
        } catch (HttpStatusCodeException ex) {
            throw new ApiException(503, "商品查询服务暂不可用，请稍后重试");
        } catch (Exception ex) {
            throw new ApiException(503, "商品查询服务暂不可用，请稍后重试");
        }
    }
}
