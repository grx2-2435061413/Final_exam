package com.adecosystem.news;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import com.adecosystem.common.AdHubClient;
import com.adecosystem.common.AdLandingToken;
import com.adecosystem.common.ApiException;
import com.adecosystem.common.Ids;
import com.adecosystem.common.TimeUtils;

@Service
public class NewsAdService {

    private static final Logger log = LoggerFactory.getLogger(NewsAdService.class);

    private final JdbcTemplate jdbc;
    private final AdHubClient adHubClient;
    private final String shopBaseUrl;
    private final String adLandingSecret;

    public NewsAdService(JdbcTemplate jdbc, AdHubClient adHubClient,
                         @Value("${app.shop.base-url}") String shopBaseUrl,
                         @Value("${app.ad-landing.secret}") String adLandingSecret) {
        this.jdbc = jdbc;
        this.adHubClient = adHubClient;
        this.shopBaseUrl = shopBaseUrl;
        this.adLandingSecret = adLandingSecret;
    }

    public void syncSlot(String slotId) {
        List<Map<String, Object>> slots = jdbc.queryForList("SELECT slot_id, slot_name, position_code, ad_format, width, height, status FROM ad_slot WHERE slot_id = ?", slotId);
        if (slots.isEmpty()) {
            throw new ApiException(404, "广告位不存在");
        }
        Map<String, Object> slot = slots.get(0);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("slot_id", slot.get("slot_id"));
        body.put("slot_name", slot.get("slot_name"));
        body.put("position_code", slot.get("position_code"));
        body.put("ad_format", slot.get("ad_format"));
        body.put("width", slot.get("width"));
        body.put("height", slot.get("height"));
        body.put("status", slot.get("status"));
        try {
            adHubClient.syncSlot(body);
            jdbc.update("UPDATE ad_slot SET sync_status = 'SYNCED', synced_at = ?, updated_at = ? WHERE slot_id = ?", TimeUtils.now(), TimeUtils.now(), slotId);
        } catch (Exception ex) {
            jdbc.update("UPDATE ad_slot SET sync_status = 'FAILED', updated_at = ? WHERE slot_id = ?", TimeUtils.now(), slotId);
            throw ex instanceof ApiException ? (ApiException) ex : new ApiException("广告位同步失败");
        }
    }

    public Map<String, Object> requestAd(String uid, String slotId, String contextCategory) {
        List<Map<String, Object>> slots = jdbc.queryForList("SELECT slot_id, status, sync_status FROM ad_slot WHERE slot_id = ?", slotId);
        if (slots.isEmpty() || !"ENABLED".equals(String.valueOf(slots.get(0).get("status")))) {
            return noAd("NO_SLOT");
        }
        if (!"SYNCED".equals(String.valueOf(slots.get(0).get("sync_status")))) {
            try {
                syncSlot(slotId);
            } catch (Exception ex) {
                log.warn("Slot sync failed slot={}: {}", slotId, ex.getMessage());
                return noAd("NO_SLOT");
            }
        }
        String requestId = Ids.next("req");
        try {
            Map<String, Object> data = adHubClient.requestAd(uid, slotId, requestId, contextCategory);
            Object ad = data == null ? null : data.get("ad");
            if (!(ad instanceof Map)) {
                Map<String, Object> result = new LinkedHashMap<>();
                result.put("ad", null);
                result.put("reason", data == null ? "NO_MATCH" : data.get("reason"));
                return result;
            }
            @SuppressWarnings("unchecked")
            Map<String, Object> adMap = (Map<String, Object>) ad;
            jdbc.update("INSERT INTO ad_request_local(request_id, uid, slot_id, ad_id, landing_url, created_at) VALUES (?, ?, ?, ?, ?, ?)",
                    requestId, uid, slotId, adMap.get("ad_id"), adMap.get("landing_url"), TimeUtils.now());
            adMap.put("request_id", requestId);
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("ad", adMap);
            result.put("reason", null);
            return result;
        } catch (Exception ex) {
            log.warn("Ad request failed slot={}: {}", slotId, ex.getMessage());
            return noAd("ADHUB_UNAVAILABLE");
        }
    }

    /**
     * 媒体收入概览：直接读取广告平台按当前 app-id 统计的数据。
     */
    public Map<String, Object> mediaStats() {
        return adHubClient.mediaStats();
    }

    public void impression(String uid, String requestId, String adId) {
        Map<String, Object> request = findRequest(uid, requestId);
        if (request == null) {
            throw new ApiException("广告请求不存在");
        }
        if (count("SELECT COUNT(*) FROM ad_event_outbox WHERE request_id = ? AND event_type = 'IMPRESSION'", requestId) > 0) {
            return;
        }
        queueAndSend(uid, request, "IMPRESSION", adId == null ? String.valueOf(request.get("ad_id")) : adId);
    }

    /**
     * 记录点击后不再直接跳转到商品地址，而是用当前登录手机号签发一次性落地凭据，
     * 让电商平台据此建立会话并跳转到对应商品，实现免密落地。
     */
    public String click(String uid, String requestId) {
        if (uid == null || uid.isBlank()) {
            throw new ApiException(401, "请先登录");
        }
        Map<String, Object> request = findRequest(uid, requestId);
        if (request == null) {
            throw new ApiException("广告请求不存在");
        }
        if (count("SELECT COUNT(*) FROM ad_event_outbox WHERE request_id = ? AND event_type = 'CLICK'", requestId) == 0) {
            queueAndSend(uid, request, "CLICK", String.valueOf(request.get("ad_id")));
        }
        String productPath = productPath(request.get("landing_url"));
        String token = AdLandingToken.issue(uid, productPath, adLandingSecret, 300);
        String base = shopBaseUrl.endsWith("/")
                ? shopBaseUrl.substring(0, shopBaseUrl.length() - 1)
                : shopBaseUrl;
        return base + "/api/auth/ad-landing?token=" + URLEncoder.encode(token, StandardCharsets.UTF_8);
    }

    /**
     * 只从完整落地地址中保留商品页的路径与查询参数，域名和协议不进入凭据。
     */
    private static String productPath(Object landingUrl) {
        String url = landingUrl == null ? "" : String.valueOf(landingUrl).trim();
        if (url.isEmpty()) {
            throw new ApiException("广告落地页配置无效");
        }
        try {
            URI uri = URI.create(url);
            String path = uri.getRawPath();
            if (path == null || path.isEmpty()) {
                throw new ApiException("广告落地页配置无效");
            }
            String query = uri.getRawQuery();
            return query == null || query.isEmpty() ? path : path + "?" + query;
        } catch (IllegalArgumentException ex) {
            throw new ApiException("广告落地页配置无效");
        }
    }

    private void queueAndSend(String uid, Map<String, Object> request, String eventType, String adId) {
        String eventId = Ids.next("evt");
        LocalDateTime now = TimeUtils.now();
        jdbc.update("INSERT INTO ad_event_outbox(event_id, request_id, ad_id, slot_id, uid, event_type, occurred_at, report_status, retry_count) VALUES (?, ?, ?, ?, ?, ?, ?, 'PENDING', 0)",
                eventId, request.get("request_id"), adId, request.get("slot_id"), uid, eventType, now);
        send(eventId);
    }

    private void send(String eventId) {
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT event_id, request_id, ad_id, slot_id, uid, event_type, occurred_at, retry_count FROM ad_event_outbox WHERE event_id = ?", eventId);
        if (rows.isEmpty()) {
            return;
        }
        Map<String, Object> row = rows.get(0);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("event_id", row.get("event_id"));
        body.put("request_id", row.get("request_id"));
        body.put("ad_id", row.get("ad_id"));
        body.put("uid", row.get("uid"));
        body.put("slot_id", row.get("slot_id"));
        body.put("event_type", row.get("event_type"));
        Object occurred = row.get("occurred_at");
        body.put("occurred_at", occurred instanceof LocalDateTime ? TimeUtils.format((LocalDateTime) occurred) : String.valueOf(occurred).replace("T", " "));
        try {
            adHubClient.reportEvent(body);
            jdbc.update("UPDATE ad_event_outbox SET report_status = 'SENT', reported_at = ? WHERE event_id = ?", TimeUtils.now(), eventId);
        } catch (Exception ex) {
            int retry = row.get("retry_count") == null ? 0 : Integer.parseInt(String.valueOf(row.get("retry_count")));
            jdbc.update("UPDATE ad_event_outbox SET report_status = 'FAILED', retry_count = ? WHERE event_id = ?", retry + 1, eventId);
            log.warn("Ad event report failed eventId={}: {}", eventId, ex.getMessage());
        }
    }

    @Scheduled(initialDelay = 20000, fixedDelay = 15000)
    public void retryPending() {
        List<String> ids = jdbc.queryForList("SELECT event_id FROM ad_event_outbox WHERE report_status <> 'SENT' AND retry_count < 20 ORDER BY occurred_at LIMIT 50", String.class);
        for (String id : ids) {
            send(id);
        }
    }

    @Scheduled(initialDelay = 12000, fixedDelay = 30000)
    public void syncPendingSlots() {
        List<String> ids = jdbc.queryForList("SELECT slot_id FROM ad_slot WHERE sync_status <> 'SYNCED'", String.class);
        for (String id : ids) {
            try {
                syncSlot(id);
            } catch (Exception ex) {
                log.debug("Slot still not synced: {}", id);
            }
        }
    }

    private Map<String, Object> findRequest(String uid, String requestId) {
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT request_id, uid, slot_id, ad_id, landing_url FROM ad_request_local WHERE request_id = ? AND uid = ?", requestId, uid);
        return rows.isEmpty() ? null : rows.get(0);
    }

    private Map<String, Object> noAd(String reason) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("ad", null);
        result.put("reason", reason);
        return result;
    }

    private int count(String sql, Object... args) {
        Integer value = jdbc.queryForObject(sql, Integer.class, args);
        return value == null ? 0 : value;
    }
}
