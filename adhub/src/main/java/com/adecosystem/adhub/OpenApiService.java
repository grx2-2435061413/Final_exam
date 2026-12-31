package com.adecosystem.adhub;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.adecosystem.common.ApiException;
import com.adecosystem.common.TimeUtils;

@Service
public class OpenApiService {

    private static final Map<String, Integer> WEIGHTS = Map.of(
            "VIEW_PRODUCT", 1, "CLICK_PRODUCT", 1, "SEARCH", 1, "ADD_CART", 2, "PLACE_ORDER", 3);
    private static final Set<String> SLOT_STATUSES = Set.of("ENABLED", "DISABLED");

    private final JdbcTemplate jdbc;

    public OpenApiService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional
    public Map<String, Object> behavior(String memberId, String memberType, Map<String, Object> body) {
        requireType(memberType, "ECOMMERCE", "只有电商会员可以上报行为事件");
        String eventId = text(body.get("event_id"), "event_id");
        String uid = text(body.get("uid"), "uid");
        String eventType = text(body.get("event_type"), "event_type").toUpperCase();
        String rawCategory = optional(body.get("category_code"));
        String category = rawCategory == null ? null : rawCategory.toUpperCase();
        String productId = optional(body.get("product_id"));
        Integer weight = WEIGHTS.get(eventType);
        if (weight == null) {
            throw new ApiException("不支持的行为事件类型：" + eventType);
        }
        if (category == null && !"SEARCH".equals(eventType)) {
            throw new ApiException("category_code 不能为空");
        }
        if (category != null && count("SELECT COUNT(*) FROM category WHERE category_code = ? AND enabled = 1", category) == 0) {
            throw new ApiException("商品类目不存在：" + category);
        }
        LocalDateTime occurred = parseTime(body.get("occurred_at"));
        LocalDateTime now = TimeUtils.now();
        int inserted = jdbc.update("INSERT IGNORE INTO behavior_event(event_id, source_member_id, uid, event_type, product_id, category_code, occurred_at, received_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                eventId, memberId, uid, eventType, productId, category, occurred, now);
        if (inserted > 0 && category != null) {
            jdbc.update("INSERT INTO user_interest(uid, category_code, score, update_source, updated_at) VALUES (?, ?, ?, 'SYSTEM', ?) ON DUPLICATE KEY UPDATE score = score + VALUES(score), update_source = 'SYSTEM', updated_at = VALUES(updated_at)",
                    uid, category, weight, now);
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("accepted", true);
        data.put("duplicate", inserted == 0);
        data.put("event_id", eventId);
        return data;
    }

    public Map<String, Object> syncSlot(String memberId, String memberType, Map<String, Object> body) {
        requireType(memberType, "MEDIA", "只有媒体会员可以同步广告位");
        String slotId = text(body.get("slot_id"), "slot_id");
        String status = optional(body.get("status"));
        if (status == null) {
            status = "ENABLED";
        }
        status = status.toUpperCase();
        if (!SLOT_STATUSES.contains(status)) {
            throw new ApiException("广告位状态只能是 ENABLED 或 DISABLED");
        }
        List<Map<String, Object>> existing = jdbc.queryForList("SELECT media_member_id FROM media_slot WHERE slot_id = ?", slotId);
        if (!existing.isEmpty() && !memberId.equals(String.valueOf(existing.get(0).get("media_member_id")))) {
            throw new ApiException(403, "不能修改其他媒体的广告位");
        }
        String slotName = optional(body.get("slot_name"));
        if (slotName == null) {
            slotName = slotId;
        }
        String position = optional(body.get("position_code"));
        Integer width = integerOrNull(body.get("width"));
        Integer height = integerOrNull(body.get("height"));
        String format = optional(body.get("ad_format"));
        if (format == null) {
            format = "IMAGE_TEXT";
        }
        jdbc.update("INSERT INTO media_slot(slot_id, media_member_id, slot_name, position_code, ad_format, width, height, status, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?) ON DUPLICATE KEY UPDATE slot_name = VALUES(slot_name), position_code = VALUES(position_code), ad_format = VALUES(ad_format), width = VALUES(width), height = VALUES(height), status = VALUES(status), updated_at = VALUES(updated_at)",
                slotId, memberId, slotName, position, format, width, height, status, TimeUtils.now());
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("slot_id", slotId);
        data.put("status", status);
        data.put("synced", true);
        return data;
    }

    private void requireType(String actual, String expected, String message) {
        if (!expected.equals(actual)) {
            throw new ApiException(403, message);
        }
    }

    private int count(String sql, Object... args) {
        Integer value = jdbc.queryForObject(sql, Integer.class, args);
        return value == null ? 0 : value;
    }

    private static LocalDateTime parseTime(Object value) {
        if (value == null) {
            return TimeUtils.now();
        }
        try {
            return TimeUtils.parse(String.valueOf(value));
        } catch (ApiException ex) {
            return TimeUtils.now();
        }
    }

    static String text(Object value, String label) {
        if (value == null || String.valueOf(value).isBlank()) {
            throw new ApiException(label + "不能为空");
        }
        return String.valueOf(value).trim();
    }

    static String optional(Object value) {
        return value == null || String.valueOf(value).isBlank() ? null : String.valueOf(value).trim();
    }

    static Integer integerOrNull(Object value) {
        if (value == null || String.valueOf(value).isBlank()) {
            return null;
        }
        try {
            return Integer.parseInt(String.valueOf(value));
        } catch (Exception ex) {
            throw new ApiException("数字格式不正确");
        }
    }
}
