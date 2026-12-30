package com.adecosystem.shop;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import com.adecosystem.common.AdHubClient;
import com.adecosystem.common.Ids;
import com.adecosystem.common.TimeUtils;

@Service
public class BehaviorService {

    private static final Logger log = LoggerFactory.getLogger(BehaviorService.class);

    private final JdbcTemplate jdbc;
    private final AdHubClient adHubClient;

    public BehaviorService(JdbcTemplate jdbc, AdHubClient adHubClient) {
        this.jdbc = jdbc;
        this.adHubClient = adHubClient;
    }

    public void record(String uid, String eventType, String productId, String categoryCode) {
        String eventId = Ids.next("evt");
        jdbc.update("INSERT INTO behavior_event(event_id, uid, event_type, product_id, category_code, occurred_at, report_status, retry_count) VALUES (?, ?, ?, ?, ?, ?, 'PENDING', 0)",
                eventId, uid, eventType, productId, categoryCode, TimeUtils.now());
        send(eventId);
    }

    private void send(String eventId) {
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT event_id, uid, event_type, product_id, category_code, occurred_at, retry_count FROM behavior_event WHERE event_id = ?", eventId);
        if (rows.isEmpty()) {
            return;
        }
        Map<String, Object> row = rows.get(0);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("event_id", row.get("event_id"));
        body.put("uid", row.get("uid"));
        body.put("event_type", row.get("event_type"));
        body.put("product_id", row.get("product_id"));
        body.put("category_code", row.get("category_code"));
        body.put("occurred_at", String.valueOf(row.get("occurred_at")).replace("T", " "));
        try {
            adHubClient.behaviorEvent(body);
            jdbc.update("UPDATE behavior_event SET report_status = 'SENT', reported_at = ? WHERE event_id = ?", TimeUtils.now(), eventId);
        } catch (Exception ex) {
            int retry = row.get("retry_count") == null ? 0 : Integer.parseInt(String.valueOf(row.get("retry_count")));
            jdbc.update("UPDATE behavior_event SET report_status = 'FAILED', retry_count = ?, reported_at = NULL WHERE event_id = ?", retry + 1, eventId);
            log.warn("Behavior report failed eventId={}: {}", eventId, ex.getMessage());
        }
    }

    @Scheduled(initialDelay = 15000, fixedDelay = 15000)
    public void retryPending() {
        List<String> ids = jdbc.queryForList("SELECT event_id FROM behavior_event WHERE report_status <> 'SENT' AND retry_count < 20 ORDER BY occurred_at LIMIT 50", String.class);
        for (String id : ids) {
            send(id);
        }
    }
}
