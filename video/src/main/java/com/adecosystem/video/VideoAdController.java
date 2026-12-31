package com.adecosystem.video;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import javax.servlet.http.HttpSession;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.adecosystem.common.AdLandingToken;
import com.adecosystem.common.ApiException;
import com.adecosystem.common.Auth;

@RestController
@RequestMapping("/api")
public class VideoAdController {

    private final VideoAdService adService;
    private final String shopBaseUrl;
    private final String adLandingSecret;

    public VideoAdController(VideoAdService adService,
                             @Value("${app.shop.base-url}") String shopBaseUrl,
                             @Value("${app.ad-landing.secret:local-ad-landing-secret-change-me}") String adLandingSecret) {
        this.adService = adService;
        this.shopBaseUrl = shopBaseUrl.endsWith("/") ? shopBaseUrl.substring(0, shopBaseUrl.length() - 1) : shopBaseUrl;
        this.adLandingSecret = adLandingSecret;
    }

    @GetMapping("/ad")
    public Map<String, Object> ad(@RequestParam("slotId") String slotId,
                                  @RequestParam(value = "contextCategory", required = false) String contextCategory,
                                  HttpSession session) {
        return adService.requestAd(Auth.uid(session), slotId, optional(contextCategory));
    }

    @PostMapping("/ad/impression")
    public Map<String, Object> impression(@RequestBody Map<String, Object> body, HttpSession session) {
        adService.impression(Auth.uid(session), text(body.get("request_id"), "request_id"), optional(body.get("ad_id")));
        return Map.of("ok", true);
    }

    @GetMapping("/ad/click")
    public ResponseEntity<Void> click(@RequestParam("requestId") String requestId, HttpSession session) {
        try {
            String uid = Auth.uid(session);
            if (uid == null) {
                return ResponseEntity.notFound().build();
            }
            // 先保留广告平台的点击上报，再以当前手机号签发一次性落地令牌。
            String landing = adService.click(uid, requestId);
            String token = AdLandingToken.issue(uid, landingPath(landing), adLandingSecret, 300);
            String target = shopBaseUrl + "/api/auth/ad-landing?token="
                    + URLEncoder.encode(token, StandardCharsets.UTF_8);
            return ResponseEntity.status(HttpStatus.FOUND).location(URI.create(target)).build();
        } catch (ApiException ex) {
            return ResponseEntity.notFound().build();
        }
    }

    private String landingPath(String landing) {
        if (landing == null || landing.isBlank() || "null".equals(landing)) {
            throw new ApiException("广告落地页不存在");
        }
        if (landing.startsWith(shopBaseUrl + "/")) {
            return landing.substring(shopBaseUrl.length());
        }
        try {
            URI uri = URI.create(landing);
            String path = uri.getRawPath();
            if (path == null || path.isBlank()) {
                throw new ApiException("广告落地页不存在");
            }
            return uri.getRawQuery() == null ? path : path + "?" + uri.getRawQuery();
        } catch (IllegalArgumentException ex) {
            throw new ApiException("广告落地页不存在");
        }
    }

    private static String text(Object value, String label) {
        if (value == null || String.valueOf(value).isBlank()) {
            throw new ApiException(label + "不能为空");
        }
        return String.valueOf(value).trim();
    }

    private static String optional(Object value) {
        return value == null || String.valueOf(value).isBlank() ? null : String.valueOf(value).trim();
    }
}

