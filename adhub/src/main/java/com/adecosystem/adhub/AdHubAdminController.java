package com.adecosystem.adhub;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.servlet.http.HttpSession;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.adecosystem.common.ApiException;
import com.adecosystem.common.Auth;

@RestController
@RequestMapping("/api/admin")
public class AdHubAdminController {

    private final AdHubManagementService service;

    public AdHubAdminController(AdHubManagementService service) {
        this.service = service;
    }

    // ------------------------------------------------------------------ system admin
    @GetMapping("/system/members")
    public List<Map<String, Object>> members(HttpSession session) {
        Auth.requireRole(session, "PLATFORM_ADMIN");
        return service.listMembers();
    }

    @PostMapping("/system/members")
    public Map<String, Object> createMember(@RequestBody Map<String, Object> body, HttpSession session) {
        Auth.requireRole(session, "PLATFORM_ADMIN");
        return service.createMember(body);
    }

    @PostMapping("/system/members/{id}/status")
    public Map<String, Object> memberStatus(@PathVariable("id") String id, @RequestBody Map<String, Object> body, HttpSession session) {
        Auth.requireRole(session, "PLATFORM_ADMIN");
        service.setMemberStatus(id, text(body.get("status"), "状态").toUpperCase());
        return Map.of("ok", true);
    }

    @GetMapping("/system/ads")
    public List<Map<String, Object>> reviewAds(@RequestParam(value = "status", required = false) String status, HttpSession session) {
        Auth.requireRole(session, "PLATFORM_ADMIN");
        return service.listAdsForReview(status == null || status.isBlank() ? "PENDING" : status.toUpperCase());
    }

    @PostMapping("/system/ads/{id}/review")
    public Map<String, Object> review(@PathVariable("id") String id, @RequestBody Map<String, Object> body, HttpSession session) {
        Auth.requireRole(session, "PLATFORM_ADMIN");
        service.review(id, Auth.adminId(session), text(body.get("action"), "审核动作"), optional(body.get("reason")));
        return Map.of("ok", true);
    }

    @GetMapping("/system/interests")
    public List<Map<String, Object>> interests(@RequestParam(value = "uid", required = false) String uid, HttpSession session) {
        Auth.requireRole(session, "PLATFORM_ADMIN");
        return service.listInterests(uid);
    }

    @PostMapping("/system/interests")
    public Map<String, Object> upsertInterest(@RequestBody Map<String, Object> body, HttpSession session) {
        Auth.requireRole(session, "PLATFORM_ADMIN");
        Object score = body.get("score");
        int value;
        try {
            value = Integer.parseInt(String.valueOf(score));
        } catch (Exception ex) {
            throw new ApiException("分数格式不正确");
        }
        service.upsertInterest(text(body.get("uid"), "UID"), text(body.get("category_code"), "类目"), value);
        return Map.of("ok", true);
    }

    @DeleteMapping("/system/interests")
    public Map<String, Object> deleteInterest(@RequestParam("uid") String uid, @RequestParam("category_code") String category, HttpSession session) {
        Auth.requireRole(session, "PLATFORM_ADMIN");
        service.deleteInterest(uid, category);
        return Map.of("ok", true);
    }

    @PostMapping("/system/interests/clear")
    public Map<String, Object> clearInterests(@RequestBody Map<String, Object> body, HttpSession session) {
        Auth.requireRole(session, "PLATFORM_ADMIN");
        service.clearInterests(text(body.get("uid"), "UID"));
        return Map.of("ok", true);
    }

    @GetMapping("/system/stats")
    public Map<String, Object> platformStats(HttpSession session) {
        Auth.requireRole(session, "PLATFORM_ADMIN");
        return service.platformStats();
    }

    @GetMapping("/system/settlements")
    public List<Map<String, Object>> settlements(HttpSession session) {
        Auth.requireRole(session, "PLATFORM_ADMIN");
        return service.listSettlements(null);
    }

    @PostMapping("/system/settlements/generate")
    public Map<String, Object> generate(@RequestBody(required = false) Map<String, Object> body, HttpSession session) {
        Auth.requireRole(session, "PLATFORM_ADMIN");
        LocalDate date = null;
        if (body != null && optional(body.get("date")) != null) {
            try {
                date = LocalDate.parse(String.valueOf(body.get("date")).trim());
            } catch (Exception ex) {
                throw new ApiException("日期格式应为 yyyy-MM-dd");
            }
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("generated", service.generateSettlements(date));
        data.put("date", date == null ? LocalDate.now().minusDays(1).toString() : date.toString());
        return data;
    }

    @PostMapping("/system/settlements/{id}/confirm")
    public Map<String, Object> confirm(@PathVariable("id") String id, HttpSession session) {
        Auth.requireRole(session, "PLATFORM_ADMIN");
        service.confirmSettlement(id);
        return Map.of("ok", true);
    }

    // ------------------------------------------------------------------ advertiser
    @GetMapping("/advertiser/ads")
    public List<Map<String, Object>> advertiserAds(HttpSession session) {
        Auth.requireRole(session, "ADVERTISER");
        return service.advertiserAds(Auth.memberId(session));
    }

    @PostMapping("/advertiser/ads")
    public Map<String, Object> createAd(@RequestBody Map<String, Object> body,
                                        @RequestParam(value = "submit", defaultValue = "false") boolean submit,
                                        HttpSession session) {
        Auth.requireRole(session, "ADVERTISER");
        return service.createAd(Auth.memberId(session), Auth.adminId(session), body, submit);
    }

    @PutMapping("/advertiser/ads/{id}")
    public Map<String, Object> updateAd(@PathVariable("id") String id, @RequestBody Map<String, Object> body, HttpSession session) {
        Auth.requireRole(session, "ADVERTISER");
        return service.updateAd(id, Auth.memberId(session), body);
    }

    @PostMapping("/advertiser/ads/{id}/submit")
    public Map<String, Object> submitAd(@PathVariable("id") String id, HttpSession session) {
        Auth.requireRole(session, "ADVERTISER");
        service.submitAd(id, Auth.memberId(session));
        return Map.of("ok", true);
    }

    @PostMapping("/advertiser/ads/{id}/pause")
    public Map<String, Object> pauseAd(@PathVariable("id") String id, @RequestBody Map<String, Object> body, HttpSession session) {
        Auth.requireRole(session, "ADVERTISER");
        boolean paused = Boolean.parseBoolean(String.valueOf(body.get("paused")));
        service.pauseAd(id, Auth.memberId(session), paused);
        return Map.of("ok", true);
    }

    @GetMapping("/advertiser/stats")
    public Map<String, Object> advertiserStats(HttpSession session) {
        Auth.requireRole(session, "ADVERTISER");
        return service.advertiserStats(Auth.memberId(session));
    }

    @GetMapping("/advertiser/config")
    public Map<String, Object> advertiserConfig(HttpSession session) {
        Auth.requireRole(session, "ADVERTISER");
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("shop_base_url", service.shopBaseUrl());
        data.put("ad_base_url", service.adBaseUrl());
        data.put("default_image_url", service.adBaseUrl() + "/assets/ad-default.svg");
        data.put("categories", service.categories());
        return data;
    }

    // ------------------------------------------------------------------ publisher
    @GetMapping("/publisher/stats")
    public Map<String, Object> publisherStats(HttpSession session) {
        Auth.requireRole(session, "PUBLISHER");
        return service.publisherStats(Auth.memberId(session));
    }

    @GetMapping("/publisher/settlements")
    public List<Map<String, Object>> publisherSettlements(HttpSession session) {
        Auth.requireRole(session, "PUBLISHER");
        return service.publisherSettlements(Auth.memberId(session));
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
