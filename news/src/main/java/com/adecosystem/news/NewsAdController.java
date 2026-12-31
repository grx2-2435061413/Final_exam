package com.adecosystem.news;

import java.net.URI;
import java.util.Map;

import javax.servlet.http.HttpSession;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.adecosystem.common.ApiException;
import com.adecosystem.common.Auth;

@RestController
@RequestMapping("/api")
public class NewsAdController {

    private final NewsAdService adService;

    public NewsAdController(NewsAdService adService) {
        this.adService = adService;
    }

    @GetMapping("/ad")
    public Map<String, Object> ad(@RequestParam("slotId") String slotId,
                                  @RequestParam(value = "contextCategory", required = false) String contextCategory,
                                  HttpSession session) {
        String context = optional(contextCategory);
        return adService.requestAd(Auth.uid(session), slotId, context == null ? null : context.toUpperCase());
    }

    @PostMapping("/ad/impression")
    public Map<String, Object> impression(@RequestBody Map<String, Object> body, HttpSession session) {
        adService.impression(Auth.uid(session), text(body.get("request_id"), "request_id"), optional(body.get("ad_id")));
        return Map.of("ok", true);
    }

    @GetMapping("/ad/click")
    public ResponseEntity<Void> click(@RequestParam("requestId") String requestId, HttpSession session) {
        try {
            String landing = adService.click(Auth.uid(session), requestId);
            return ResponseEntity.status(HttpStatus.FOUND).location(URI.create(landing)).build();
        } catch (ApiException ex) {
            return ResponseEntity.notFound().build();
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
