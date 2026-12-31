package com.adecosystem.shop;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.servlet.http.HttpSession;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.adecosystem.common.AdHubClient;
import com.adecosystem.common.ApiException;
import com.adecosystem.common.Auth;
import com.adecosystem.common.TimeUtils;

@RestController
@RequestMapping("/api/admin")
public class ShopAdminApiController {

    private final JdbcTemplate jdbc;
    private final ProductService productService;
    private final OrderService orderService;
    private final AdHubClient adHubClient;
    private final String adHubBaseUrl;
    private final String shopBaseUrl;

    public ShopAdminApiController(JdbcTemplate jdbc, ProductService productService, OrderService orderService,
                                  AdHubClient adHubClient,
                                  @Value("${app.adhub.base-url}") String adHubBaseUrl,
                                  @Value("${app.shop.base-url}") String shopBaseUrl) {
        this.jdbc = jdbc;
        this.productService = productService;
        this.orderService = orderService;
        this.adHubClient = adHubClient;
        this.adHubBaseUrl = trimSlash(adHubBaseUrl);
        this.shopBaseUrl = trimSlash(shopBaseUrl);
    }

    @GetMapping("/me")
    public Map<String, Object> me(HttpSession session) {
        Auth.requireRole(session, "SITE_ADMIN");
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("adminId", Auth.adminId(session));
        data.put("name", Auth.adminName(session));
        data.put("role", Auth.adminRole(session));
        return data;
    }

    @GetMapping("/config")
    public Map<String, Object> config() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("adhub_base_url", adHubBaseUrl);
        data.put("shop_base_url", shopBaseUrl);
        data.put("categories", ProductService.CATEGORIES);
        return data;
    }

    @GetMapping("/products")
    public List<Map<String, Object>> products() {
        return productService.listAll();
    }

    @PostMapping("/products")
    public Map<String, Object> createProduct(@RequestBody Map<String, Object> body) {
        return productService.create(body);
    }

    @PutMapping("/products/{id}")
    public Map<String, Object> updateProduct(@PathVariable("id") String id, @RequestBody Map<String, Object> body) {
        return productService.update(id, body);
    }

    @GetMapping("/orders")
    public List<Map<String, Object>> orders(@RequestParam(value = "start", required = false) String start,
                                            @RequestParam(value = "end", required = false) String end,
                                            @RequestParam(value = "phone", required = false) String phone) {
        validateOrderDates(start, end);
        return orderService.adminList(start, end, phone);
    }

    @PostMapping("/orders/{id}/ship")
    public Map<String, Object> ship(@PathVariable("id") String id) {
        return orderService.ship(id);
    }

    @GetMapping("/behavior-stats")
    public Map<String, Object> behaviorStats() {
        LocalDate today = LocalDate.now(TimeUtils.ZONE);
        List<Map<String, Object>> trend = new ArrayList<>();
        for (int i = 6; i >= 0; i--) {
            LocalDate day = today.minusDays(i);
            Map<String, Object> counts = jdbc.queryForMap("SELECT "
                    + "COALESCE(SUM(CASE WHEN event_type = 'VIEW_PRODUCT' THEN 1 ELSE 0 END), 0) AS views, "
                    + "COALESCE(SUM(CASE WHEN event_type = 'CLICK_PRODUCT' THEN 1 ELSE 0 END), 0) AS clicks, "
                    + "COALESCE(SUM(CASE WHEN event_type = 'SEARCH' THEN 1 ELSE 0 END), 0) AS searches "
                    + "FROM behavior_event WHERE occurred_at >= ? AND occurred_at < ?",
                    TimeUtils.format(day.atStartOfDay()), TimeUtils.format(day.plusDays(1).atStartOfDay()));
            Map<String, Object> point = new LinkedHashMap<>();
            point.put("date", day.toString());
            point.put("views", number(counts.get("views")));
            point.put("clicks", number(counts.get("clicks")));
            point.put("searches", number(counts.get("searches")));
            trend.add(point);
        }
        Map<String, Object> last = trend.get(trend.size() - 1);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("today_views", last.get("views"));
        data.put("today_clicks", last.get("clicks"));
        data.put("today_search", last.get("searches"));
        data.put("trend", trend);
        return data;
    }

    @GetMapping("/ads")
    public Map<String, Object> ads() {
        Map<String, Object> data = new LinkedHashMap<>(adHubClient.memberAds());
        data.put("cancelled_ad_ids", jdbc.queryForList("SELECT ad_id FROM ad_draft_cancel", String.class));
        return data;
    }

    @GetMapping("/ad-stats")
    public Map<String, Object> adStats() {
        return adHubClient.memberStats();
    }

    @PostMapping("/ads")
    public Map<String, Object> createAd(@RequestBody Map<String, Object> body) {
        Map<String, Object> payload = new LinkedHashMap<>(body);
        boolean submit = bool(payload.remove("submit"), false);
        validateLanding(payload);
        validateAdSchedule(payload);
        Map<String, Object> created = adHubClient.memberCreateAd(payload);
        if (submit) {
            String adId = created == null ? null : textOrNull(created.get("ad_id"));
            if (adId == null) {
                adId = textOrNull(payload.get("ad_id"));
            }
            if (adId == null) {
                throw new ApiException("广告已保存，但没有取得广告编号，请到广告列表手动提交审核");
            }
            adHubClient.memberSubmitAd(adId);
        }
        return created == null ? Map.of() : created;
    }

    @PutMapping("/ads/{id}")
    public Map<String, Object> updateAd(@PathVariable("id") String id, @RequestBody Map<String, Object> body) {
        Map<String, Object> payload = new LinkedHashMap<>(body);
        boolean submit = bool(payload.remove("submit"), false);
        validateLanding(payload);
        validateAdSchedule(payload);
        Map<String, Object> updated = adHubClient.memberUpdateAd(id, payload);
        if (submit) {
            adHubClient.memberSubmitAd(id);
            clearDraftCancel(id);
        }
        return updated == null ? Map.of() : updated;
    }

    @PostMapping("/ads/{id}/submit")
    public Map<String, Object> submitAd(@PathVariable("id") String id) {
        Map<String, Object> result = adHubClient.memberSubmitAd(id);
        clearDraftCancel(id);
        return result;
    }

    @PostMapping("/ads/{id}/cancel")
    public Map<String, Object> cancelDraft(@PathVariable("id") String id) {
        Map<String, Object> data = adHubClient.memberAds();
        Object rawAds = data.get("ads");
        boolean found = false;
        if (rawAds instanceof List) {
            for (Object raw : (List<?>) rawAds) {
                if (raw instanceof Map && id.equals(String.valueOf(((Map<?, ?>) raw).get("ad_id")))) {
                    found = true;
                    if (!"DRAFT".equals(String.valueOf(((Map<?, ?>) raw).get("audit_status")))) {
                        throw new ApiException("只有草稿广告可以取消");
                    }
                    break;
                }
            }
        }
        if (!found) {
            throw new ApiException(404, "广告不存在");
        }
        jdbc.update("INSERT IGNORE INTO ad_draft_cancel(ad_id, cancelled_at) VALUES (?, ?)", id, TimeUtils.now());
        return Map.of("ok", true);
    }

    private void clearDraftCancel(String id) {
        jdbc.update("DELETE FROM ad_draft_cancel WHERE ad_id = ?", id);
    }

    @PostMapping("/ads/{id}/pause")
    public Map<String, Object> pauseAd(@PathVariable("id") String id, @RequestBody(required = false) Map<String, Object> body) {
        boolean paused = body == null || bool(body.get("paused"), true);
        return adHubClient.memberPauseAd(id, paused);
    }

    private void validateOrderDates(String start, String end) {
        LocalDate today = LocalDate.now(TimeUtils.ZONE);
        LocalDate startDate = parseDate(start, "开始日期");
        LocalDate endDate = parseDate(end, "结束日期");
        if (startDate != null && startDate.isAfter(today)) {
            throw new ApiException("开始日期不能晚于今天");
        }
        if (startDate != null && endDate != null && !endDate.isAfter(startDate)) {
            throw new ApiException("结束日期必须晚于开始日期");
        }
    }

    private void validateAdSchedule(Map<String, Object> payload) {
        String startText = textOrNull(payload.get("start_time"));
        String endText = textOrNull(payload.get("end_time"));
        if (startText == null) {
            throw new ApiException("开始时间不能为空");
        }
        if (endText == null) {
            throw new ApiException("结束时间不能为空");
        }
        LocalDateTime start = TimeUtils.parse(startText);
        LocalDateTime end = TimeUtils.parse(endText);
        if (start.isBefore(TimeUtils.now())) {
            throw new ApiException("开始时间不能早于当前时间");
        }
        if (!end.isAfter(start)) {
            throw new ApiException("结束时间必须晚于开始时间");
        }
    }

    private static LocalDate parseDate(String value, String label) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(value.trim());
        } catch (DateTimeParseException ex) {
            throw new ApiException(label + "格式不正确");
        }
    }

    private void validateLanding(Map<String, Object> payload) {
        String landing = textOrNull(payload.get("landing_url"));
        if (landing == null || !landing.startsWith(shopBaseUrl + "/product.html?id=")) {
            throw new ApiException("落地页必须是本商城的商品详情页");
        }
        String category = textOrNull(payload.get("target_category_code"));
        if (category != null && !ProductService.CATEGORIES.contains(category.toUpperCase())) {
            throw new ApiException("目标类目不存在");
        }
        if (category != null) {
            payload.put("target_category_code", category.toUpperCase());
        }
    }

    private static long number(Object value) {
        return value == null ? 0L : new BigDecimal(String.valueOf(value)).longValue();
    }

    private static boolean bool(Object value, boolean defaultValue) {
        if (value == null) {
            return defaultValue;
        }
        return Boolean.parseBoolean(String.valueOf(value));
    }

    private static String textOrNull(Object value) {
        return value == null || String.valueOf(value).isBlank() ? null : String.valueOf(value).trim();
    }

    private static String trimSlash(String value) {
        return value != null && value.endsWith("/") ? value.substring(0, value.length() - 1) : value;
    }
}
