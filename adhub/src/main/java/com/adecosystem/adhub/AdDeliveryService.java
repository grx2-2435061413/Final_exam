package com.adecosystem.adhub;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.adecosystem.common.ApiException;
import com.adecosystem.common.Ids;
import com.adecosystem.common.TimeUtils;

@Service
public class AdDeliveryService {

    private static final BigDecimal THOUSAND = new BigDecimal("1000");

    private final JdbcTemplate jdbc;

    public AdDeliveryService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional
    public Map<String, Object> requestAd(String mediaId, String memberType, Map<String, Object> body) {
        if (!"MEDIA".equals(memberType)) {
            throw new ApiException(403, "只有媒体会员可以请求广告");
        }
        String requestId = text(body.get("request_id"), "request_id");
        String uid = text(body.get("uid"), "uid");
        String slotId = text(body.get("slot_id"), "slot_id");
        Map<String, Object> existing = findRequest(requestId);
        if (existing != null) {
            if (!uid.equals(String.valueOf(existing.get("uid"))) || !slotId.equals(String.valueOf(existing.get("slot_id")))) {
                throw new ApiException(409, "request_id 已被其他请求使用");
            }
            return response(existing.get("ad_id") == null ? null : String.valueOf(existing.get("ad_id")), String.valueOf(existing.get("result_code")));
        }
        Integer enabled = count("SELECT COUNT(*) FROM media_slot WHERE slot_id = ? AND media_member_id = ? AND status = 'ENABLED'", slotId, mediaId);
        if (enabled == 0) {
            throw new ApiException(404, "广告位不存在、未同步或已停用");
        }
        LocalDateTime now = TimeUtils.now();
        List<Map<String, Object>> interestRows = jdbc.queryForList("SELECT category_code, score FROM user_interest WHERE uid = ? ORDER BY score DESC, updated_at DESC LIMIT 5", uid);
        Map<String, Integer> scores = new LinkedHashMap<>();
        for (Map<String, Object> row : interestRows) {
            scores.put(String.valueOf(row.get("category_code")), Integer.parseInt(String.valueOf(row.get("score"))));
        }
        String context = optional(body.get("context_category"));
        List<Map<String, Object>> candidates = new ArrayList<>();
        if (context != null) {
            candidates = eligibleAds(now, List.of(context.toUpperCase()), scores);
            candidates.sort(Comparator
                    .comparing((Map<String, Object> m) -> new BigDecimal(String.valueOf(m.get("bid"))), Comparator.reverseOrder())
                    .thenComparing(m -> String.valueOf(m.get("created_at"))));
        }
        if (candidates.isEmpty()) {
            if (scores.isEmpty()) {
                return saveNoMatch(requestId, mediaId, slotId, uid, now);
            }
            candidates = eligibleAds(now, new ArrayList<>(scores.keySet()), scores);
            candidates.sort(Comparator
                    .comparing((Map<String, Object> m) -> Integer.parseInt(String.valueOf(m.get("match_score"))), Comparator.reverseOrder())
                    .thenComparing(m -> new BigDecimal(String.valueOf(m.get("bid"))), Comparator.reverseOrder())
                    .thenComparing(m -> String.valueOf(m.get("created_at"))));
        }
        if (candidates.isEmpty()) {
            return saveNoMatch(requestId, mediaId, slotId, uid, now);
        }
        Map<String, Object> ad = candidates.get(0);
        jdbc.update("INSERT INTO ad_request(request_id, media_member_id, slot_id, uid, ad_id, result_code, requested_at) VALUES (?, ?, ?, ?, ?, 'OK', ?)",
                requestId, mediaId, slotId, uid, ad.get("ad_id"), now);
        return responseForAd(ad, requestId);
    }

    @Transactional
    public Map<String, Object> reportEvent(String mediaId, String memberType, Map<String, Object> body) {
        if (!"MEDIA".equals(memberType)) {
            throw new ApiException(403, "只有媒体会员可以上报广告事件");
        }
        String eventId = text(body.get("event_id"), "event_id");
        String requestId = text(body.get("request_id"), "request_id");
        String adId = text(body.get("ad_id"), "ad_id");
        String uid = text(body.get("uid"), "uid");
        String slotId = text(body.get("slot_id"), "slot_id");
        String eventType = text(body.get("event_type"), "event_type").toUpperCase();
        if (!"IMPRESSION".equals(eventType) && !"CLICK".equals(eventType)) {
            throw new ApiException("广告事件类型只能是 IMPRESSION 或 CLICK");
        }
        if (count("SELECT COUNT(*) FROM ad_event WHERE event_id = ?", eventId) > 0) {
            return eventResult(true, false);
        }
        Map<String, Object> request = findRequest(requestId);
        if (request == null || !mediaId.equals(String.valueOf(request.get("media_member_id")))
                || !adId.equals(String.valueOf(request.get("ad_id"))) || !uid.equals(String.valueOf(request.get("uid")))
                || !slotId.equals(String.valueOf(request.get("slot_id")))) {
            throw new ApiException("广告事件与广告请求不匹配");
        }
        Map<String, Object> ad = findAd(adId);
        if (ad == null) {
            throw new ApiException("广告不存在");
        }
        LocalDateTime now = TimeUtils.now();
        LocalDateTime occurred = parseTime(body.get("occurred_at"), now);
        // Only one valid event of each type per request.
        if (count("SELECT COUNT(*) FROM ad_event WHERE request_id = ? AND event_type = ? AND valid = 1", requestId, eventType) > 0) {
            return eventResult(true, false);
        }
        boolean valid = true;
        String invalidReason = null;
        LocalDateTime impressionTime = null;
        if ("CLICK".equals(eventType)) {
            impressionTime = jdbc.query("SELECT received_at FROM ad_event WHERE request_id = ? AND event_type = 'IMPRESSION' AND valid = 1 LIMIT 1",
                    rs -> rs.next() ? rs.getObject(1, LocalDateTime.class) : null, requestId);
            if (impressionTime == null) {
                valid = false;
                invalidReason = "没有有效曝光";
            } else {
                int minutes = Integer.parseInt(config("click_valid_minutes", "30"));
                if (impressionTime.plusMinutes(minutes).isBefore(now)) {
                    valid = false;
                    invalidReason = "点击超过有效时间窗口";
                }
            }
        }
        jdbc.update("INSERT INTO ad_event(event_id, request_id, ad_id, media_member_id, slot_id, uid, event_type, occurred_at, received_at, valid, invalid_reason) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                eventId, requestId, adId, mediaId, slotId, uid, eventType, occurred, now, valid ? 1 : 0, invalidReason);
        if (!valid) {
            return eventResult(true, false);
        }
        String mode = String.valueOf(ad.get("billing_mode"));
        boolean billable = ("IMPRESSION".equals(eventType) && "CPM".equals(mode)) || ("CLICK".equals(eventType) && "CPC".equals(mode));
        if (!billable) {
            return eventResult(true, false);
        }
        BigDecimal bid = new BigDecimal(String.valueOf(ad.get("bid")));
        BigDecimal amount = "CPM".equals(mode) ? bid.divide(THOUSAND, 6, RoundingMode.HALF_UP) : bid.setScale(6, RoundingMode.HALF_UP);
        BigDecimal totalSpent = sum("SELECT COALESCE(SUM(amount), 0) FROM billing_record WHERE ad_id = ?", adId);
        BigDecimal todaySpent = sum("SELECT COALESCE(SUM(amount), 0) FROM billing_record WHERE ad_id = ? AND stat_date = ?", adId, now.toLocalDate());
        if (totalSpent.add(amount).compareTo(new BigDecimal(String.valueOf(ad.get("budget_total")))) > 0
                || todaySpent.add(amount).compareTo(new BigDecimal(String.valueOf(ad.get("budget_daily")))) > 0) {
            return eventResult(true, false);
        }
        BigDecimal rate = new BigDecimal(config("commission_rate", "0.10"));
        BigDecimal commission = amount.multiply(rate).setScale(6, RoundingMode.HALF_UP);
        BigDecimal mediaIncome = amount.subtract(commission).setScale(6, RoundingMode.HALF_UP);
        jdbc.update("INSERT INTO billing_record(bill_id, event_id, ad_id, media_member_id, slot_id, uid, billing_mode, amount, commission_rate, platform_commission, media_income, stat_date, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                Ids.next("bl"), eventId, adId, mediaId, slotId, uid, mode, amount, rate, commission, mediaIncome, now.toLocalDate(), now);
        return eventResult(true, true);
    }

    private List<Map<String, Object>> eligibleAds(LocalDateTime now, List<String> categories, Map<String, Integer> scores) {
        if (categories == null || categories.isEmpty()) {
            return new ArrayList<>();
        }
        StringBuilder adSql = new StringBuilder("SELECT c.ad_id, c.member_id, c.title, c.description, c.image_url, c.landing_url, c.target_category_code, c.billing_mode, c.bid, c.budget_total, c.budget_daily, c.created_at FROM ad_campaign c JOIN member m ON c.member_id = m.member_id WHERE c.audit_status = 'APPROVED' AND c.paused = 0 AND m.status = 'ACTIVE' AND c.start_time <= ? AND c.end_time >= ? AND c.target_category_code IN (");
        List<Object> args = new ArrayList<>();
        args.add(now);
        args.add(now);
        for (int i = 0; i < categories.size(); i++) {
            if (i > 0) {
                adSql.append(",");
            }
            adSql.append("?");
        }
        adSql.append(")");
        args.addAll(categories);
        List<Map<String, Object>> ads = jdbc.queryForList(adSql.toString(), args.toArray());
        LocalDate today = now.toLocalDate();
        List<Map<String, Object>> candidates = new ArrayList<>();
        for (Map<String, Object> ad : ads) {
            String adId = String.valueOf(ad.get("ad_id"));
            BigDecimal totalSpent = sum("SELECT COALESCE(SUM(amount), 0) FROM billing_record WHERE ad_id = ?", adId);
            BigDecimal todaySpent = sum("SELECT COALESCE(SUM(amount), 0) FROM billing_record WHERE ad_id = ? AND stat_date = ?", adId, today);
            if (totalSpent.compareTo(new BigDecimal(String.valueOf(ad.get("budget_total")))) >= 0) {
                continue;
            }
            if (todaySpent.compareTo(new BigDecimal(String.valueOf(ad.get("budget_daily")))) >= 0) {
                continue;
            }
            ad.put("match_score", scores.getOrDefault(String.valueOf(ad.get("target_category_code")), 0));
            ad.put("spent_total", totalSpent);
            ad.put("spent_today", todaySpent);
            candidates.add(ad);
        }
        return candidates;
    }

    private Map<String, Object> response(String adId, String resultCode) {
        if (adId == null) {
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("ad", null);
            data.put("reason", "NO_MATCH");
            return data;
        }
        Map<String, Object> ad = findAd(adId);
        if (ad == null) {
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("ad", null);
            data.put("reason", "NO_MATCH");
            return data;
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("ad", adPayload(ad, null));
        data.put("reason", null);
        return data;
    }

    private Map<String, Object> saveNoMatch(String requestId, String mediaId, String slotId, String uid, LocalDateTime now) {
        jdbc.update("INSERT INTO ad_request(request_id, media_member_id, slot_id, uid, ad_id, result_code, requested_at) VALUES (?, ?, ?, ?, NULL, 'NO_MATCH', ?)",
                requestId, mediaId, slotId, uid, now);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("ad", null);
        data.put("reason", "NO_MATCH");
        return data;
    }

    private Map<String, Object> responseForAd(Map<String, Object> ad, String requestId) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("ad", adPayload(ad, requestId));
        data.put("reason", null);
        return data;
    }

    private Map<String, Object> adPayload(Map<String, Object> ad, String requestId) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("ad_id", ad.get("ad_id"));
        data.put("title", ad.get("title"));
        data.put("description", ad.get("description"));
        data.put("image_url", ad.get("image_url"));
        data.put("landing_url", ad.get("landing_url"));
        data.put("request_id", requestId);
        return data;
    }

    private Map<String, Object> findRequest(String requestId) {
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT request_id, media_member_id, slot_id, uid, ad_id, result_code FROM ad_request WHERE request_id = ?", requestId);
        return rows.isEmpty() ? null : rows.get(0);
    }

    private Map<String, Object> findAd(String adId) {
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT ad_id, member_id, title, description, image_url, landing_url, target_category_code, billing_mode, bid, budget_total, budget_daily, created_at FROM ad_campaign WHERE ad_id = ?", adId);
        return rows.isEmpty() ? null : rows.get(0);
    }

    private Map<String, Object> eventResult(boolean accepted, boolean billable) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("accepted", accepted);
        data.put("billable", billable);
        return data;
    }

    private BigDecimal sum(String sql, Object... args) {
        BigDecimal value = jdbc.queryForObject(sql, BigDecimal.class, args);
        return value == null ? BigDecimal.ZERO : value;
    }

    private int count(String sql, Object... args) {
        Integer value = jdbc.queryForObject(sql, Integer.class, args);
        return value == null ? 0 : value;
    }

    private String config(String key, String defaultValue) {
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT config_value FROM platform_config WHERE config_key = ?", key);
        return rows.isEmpty() ? defaultValue : String.valueOf(rows.get(0).get("config_value"));
    }

    private static LocalDateTime parseTime(Object value, LocalDateTime fallback) {
        if (value == null) return fallback;
        try {
            return TimeUtils.parse(String.valueOf(value));
        } catch (ApiException ex) {
            return fallback;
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
