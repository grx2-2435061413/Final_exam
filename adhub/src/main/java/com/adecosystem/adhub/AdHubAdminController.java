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
    private final ShopCatalogClient shopCatalogClient;

    public AdHubAdminController(AdHubManagementService service, ShopCatalogClient shopCatalogClient) {
        this.service = service;
        this.shopCatalogClient = shopCatalogClient;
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
    public List<Map<String, Object>> interests(@RequestParam(value = "uid", required = false) String uid,
                                               @RequestParam(value = "category_code", required = false) String categoryCode,
                                               HttpSession session) {
        Auth.requireRole(session, "PLATFORM_ADMIN");
        return service.listInterests(uid, categoryCode);
    }

    @GetMapping("/system/categories")
    public List<Map<String, Object>> categories(HttpSession session) {
        Auth.requireRole(session, "PLATFORM_ADMIN");
        return service.categories();
    }

    @GetMapping("/system/user-path")
    public Map<String, Object> userPath(@RequestParam(value = "phone", required = false) String phone, HttpSession session) {
        Auth.requireRole(session, "PLATFORM_ADMIN");
        return service.userPath(phone);
    }

    @GetMapping("/system/ad-diagnosis")
    public Map<String, Object> adDiagnosis(HttpSession session) {
        Auth.requireRole(session, "PLATFORM_ADMIN");
        return service.adDiagnosis();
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

    @DeleteMapping("/advertiser/ads/{id}")
    public Map<String, Object> deleteDraft(@PathVariable("id") String id, HttpSession session) {
        Auth.requireRole(session, "ADVERTISER");
        service.deleteDraft(id, Auth.memberId(session));
        return Map.of("ok", true);
    }

    @GetMapping("/advertiser/stats")
    public Map<String, Object> advertiserStats(HttpSession session) {
        Auth.requireRole(session, "ADVERTISER");
        return service.advertiserStats(Auth.memberId(session));
    }

    @GetMapping("/advertiser/trend")
    public List<Map<String, Object>> advertiserTrend(HttpSession session) {
        Auth.requireRole(session, "ADVERTISER");
        return service.advertiserTrend(Auth.memberId(session));
    }

    @GetMapping("/advertiser/user-data")
    public Map<String, Object> advertiserUserData(HttpSession session) {
        Auth.requireRole(session, "ADVERTISER");
        return service.advertiserUserData(Auth.memberId(session));
    }

    @GetMapping("/advertiser/products")
    public List<Map<String, Object>> products(@RequestParam(value = "keyword", required = false) String keyword, HttpSession session) {
        Auth.requireRole(session, "ADVERTISER");
        return shopCatalogClient.search(keyword);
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
        Map<String, Object> data = service.publisherStats(Auth.memberId(session));
        data.put("trend", service.publisherTrend(Auth.memberId(session)));
        return data;
    }

    @GetMapping("/publisher/settlements")
    public List<Map<String, Object>> publisherSettlements(HttpSession session) {
        Auth.requireRole(session, "PUBLISHER");
        return service.publisherSettlements(Auth.memberId(session));
    }

    @GetMapping("/publisher/slots")
    public List<Map<String, Object>> publisherSlots(HttpSession session) {
        Auth.requireRole(session, "PUBLISHER");
        return service.publisherSlots(Auth.memberId(session));
    }

    @PostMapping("/publisher/slots")
    public Map<String, Object> createSlot(@RequestBody Map<String, Object> body, HttpSession session) {
        Auth.requireRole(session, "PUBLISHER");
        return service.createSlot(Auth.memberId(session), body);
    }

    @PutMapping("/publisher/slots/{id}")
    public Map<String, Object> updateSlot(@PathVariable("id") String id, @RequestBody Map<String, Object> body, HttpSession session) {
        Auth.requireRole(session, "PUBLISHER");
        return service.updateSlot(Auth.memberId(session), id, body);
    }

    @PostMapping("/publisher/slots/{id}/status")
    public Map<String, Object> slotStatus(@PathVariable("id") String id, @RequestBody Map<String, Object> body, HttpSession session) {
        Auth.requireRole(session, "PUBLISHER");
        service.setSlotStatus(Auth.memberId(session), id, text(body.get("status"), "状态"));
        return Map.of("ok", true);
    }

    @DeleteMapping("/publisher/slots/{id}")
    public Map<String, Object> deleteSlot(@PathVariable("id") String id, HttpSession session) {
        Auth.requireRole(session, "PUBLISHER");
        service.deleteSlot(Auth.memberId(session), id);
        return Map.of("ok", true);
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
