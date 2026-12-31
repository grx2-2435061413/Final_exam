package com.adecosystem.shop;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.servlet.http.HttpServletRequest;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.adecosystem.common.ApiException;

/**
 * 开放给广告平台使用的在售商品目录，仅用应用凭证（X-App-Id / X-App-Secret）认证。
 * 该路径位于 /api/open/** 下，不经过普通用户会话拦截器。
 */
@RestController
@RequestMapping("/api/open/catalog")
public class ShopOpenApiController {

    private final ProductService productService;
    private final String openAppId;
    private final String openAppSecret;
    private final String shopBaseUrl;

    public ShopOpenApiController(ProductService productService,
                                 @Value("${app.open.app-id}") String openAppId,
                                 @Value("${app.open.app-secret}") String openAppSecret,
                                 @Value("${app.shop.base-url}") String shopBaseUrl) {
        this.productService = productService;
        this.openAppId = openAppId;
        this.openAppSecret = openAppSecret;
        this.shopBaseUrl = trimSlash(shopBaseUrl);
    }

    @GetMapping("/products")
    public List<Map<String, Object>> products(@RequestParam(value = "keyword", required = false) String keyword,
                                              HttpServletRequest request) {
        String appId = request.getHeader("X-App-Id");
        String appSecret = request.getHeader("X-App-Secret");
        if (!same(appId, openAppId) || !same(appSecret, openAppSecret)) {
            throw new ApiException(401, "应用认证失败");
        }
        List<Map<String, Object>> result = new ArrayList<>();
        for (Map<String, Object> product : productService.listOnSale(keyword, null)) {
            Map<String, Object> item = new LinkedHashMap<>();
            String productId = String.valueOf(product.get("product_id"));
            item.put("product_id", productId);
            item.put("name", product.get("name"));
            item.put("category_code", product.get("category_code"));
            item.put("category_name", ProductService.CATEGORY_NAMES.getOrDefault(String.valueOf(product.get("category_code")), "其他"));
            item.put("price", product.get("price"));
            item.put("landing_url", shopBaseUrl + "/product.html?id=" + productId);
            result.add(item);
        }
        return result;
    }

    private static boolean same(String actual, String expected) {
        if (actual == null || expected == null) {
            return false;
        }
        return MessageDigest.isEqual(actual.getBytes(StandardCharsets.UTF_8), expected.getBytes(StandardCharsets.UTF_8));
    }

    private static String trimSlash(String value) {
        return value != null && value.endsWith("/") ? value.substring(0, value.length() - 1) : value;
    }
}
