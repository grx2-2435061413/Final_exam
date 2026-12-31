package com.adecosystem.video;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javax.servlet.http.HttpSession;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.adecosystem.common.AdHubClient;
import com.adecosystem.common.ApiException;
import com.adecosystem.common.Auth;
import com.adecosystem.common.Ids;
import com.adecosystem.common.TimeUtils;

@RestController
@RequestMapping("/api/admin")
public class VideoAdminController {

    private static final Logger log = LoggerFactory.getLogger(VideoAdminController.class);
    private static final Set<String> CATEGORIES = Set.of("SCIENCE", "ENT", "EDU", "DIGITAL", "SPORTS", "GAME");

    private final JdbcTemplate jdbc;
    private final VideoAdService adService;
    private final AdHubClient adHubClient;
    private final String adhubBaseUrl;

    public VideoAdminController(JdbcTemplate jdbc, VideoAdService adService, AdHubClient adHubClient,
                                @Value("${app.adhub.base-url}") String adhubBaseUrl) {
        this.jdbc = jdbc;
        this.adService = adService;
        this.adHubClient = adHubClient;
        this.adhubBaseUrl = adhubBaseUrl.endsWith("/") ? adhubBaseUrl.substring(0, adhubBaseUrl.length() - 1) : adhubBaseUrl;
    }

    @GetMapping("/me")
    public Map<String, Object> me(HttpSession session) {
        Auth.requireRole(session, "SITE_ADMIN");
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("adminId", Auth.adminId(session));
        data.put("name", Auth.adminName(session));
        data.put("role", "SITE_ADMIN");
        data.put("adhubBaseUrl", adhubBaseUrl);
        data.put("publisherUrl", adhubBaseUrl + "/index.html?account=video_pub");
        return data;
    }

    // ------------------------------------------------------------------ videos
    @GetMapping("/videos")
    public List<Map<String, Object>> videos(HttpSession session) {
        Auth.requireRole(session, "SITE_ADMIN");
        return jdbc.queryForList("SELECT video_id, title, summary, video_url, content, cover_url, content_category, status, push_home, published_at, created_at, updated_at FROM video ORDER BY created_at DESC");
    }

    @PostMapping("/videos")
    @Transactional
    public Map<String, Object> createVideo(@RequestBody Map<String, Object> body, HttpSession session) {
        Auth.requireRole(session, "SITE_ADMIN");
        String id = Ids.next("video");
        LocalDateTime now = TimeUtils.now();
        jdbc.update("INSERT INTO video(video_id, title, summary, video_url, content, cover_url, content_category, status, push_home, published_at, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, 'DRAFT', ?, NULL, ?, ?)",
                id, title(body.get("title")), summary(body.get("summary")), url(body.get("video_url"), "视频链接"),
                optional(body.get("content")), optional(body.get("cover_url")), category(body.get("content_category")),
                flag(body.get("push_home")), now, now);
        return videoRow(id);
    }

    @PutMapping("/videos/{id}")
    @Transactional
    public Map<String, Object> updateVideo(@PathVariable("id") String id, @RequestBody Map<String, Object> body, HttpSession session) {
        Auth.requireRole(session, "SITE_ADMIN");
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT status FROM video WHERE video_id = ?", id);
        if (rows.isEmpty()) {
            throw new ApiException(404, "视频不存在");
        }
        if (!"DRAFT".equals(String.valueOf(rows.get(0).get("status")))) {
            throw new ApiException(409, "视频发布后不可编辑");
        }
        jdbc.update("UPDATE video SET title = ?, summary = ?, video_url = ?, content = ?, cover_url = ?, content_category = ?, push_home = ?, updated_at = ? WHERE video_id = ?",
                title(body.get("title")), summary(body.get("summary")), url(body.get("video_url"), "视频链接"),
                optional(body.get("content")), optional(body.get("cover_url")), category(body.get("content_category")),
                flag(body.get("push_home")), TimeUtils.now(), id);
        return videoRow(id);
    }

    @PostMapping("/videos/{id}/publish")
    @Transactional
    public Map<String, Object> publishVideo(@PathVariable("id") String id, HttpSession session) {
        Auth.requireRole(session, "SITE_ADMIN");
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT status, published_at FROM video WHERE video_id = ?", id);
        if (rows.isEmpty()) {
            throw new ApiException(404, "视频不存在");
        }
        if (!"PUBLISHED".equals(String.valueOf(rows.get(0).get("status")))) {
            LocalDateTime publishedAt = rows.get(0).get("published_at") == null ? TimeUtils.now() : TimeUtils.parse(String.valueOf(rows.get(0).get("published_at")).replace("T", " "));
            jdbc.update("UPDATE video SET status = 'PUBLISHED', published_at = ?, updated_at = ? WHERE video_id = ?", publishedAt, TimeUtils.now(), id);
        }
        return videoRow(id);
    }

    @PostMapping("/videos/{id}/push-home")
    @Transactional
    public Map<String, Object> pushHome(@PathVariable("id") String id, @RequestBody Map<String, Object> body, HttpSession session) {
        Auth.requireRole(session, "SITE_ADMIN");
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT push_home FROM video WHERE video_id = ?", id);
        if (rows.isEmpty()) {
            throw new ApiException(404, "视频不存在");
        }
        boolean value = body.containsKey("push_home") ? flag(body.get("push_home"))
                : String.valueOf(rows.get(0).get("push_home")).equals("0");
        jdbc.update("UPDATE video SET push_home = ?, updated_at = ? WHERE video_id = ?", value ? 1 : 0, TimeUtils.now(), id);
        return videoRow(id);
    }

    @DeleteMapping("/videos/{id}")
    @Transactional
    public Map<String, Object> deleteVideo(@PathVariable("id") String id, HttpSession session) {
        Auth.requireRole(session, "SITE_ADMIN");
        if (count("SELECT COUNT(*) FROM video WHERE video_id = ?", id) == 0) {
            throw new ApiException(404, "视频不存在");
        }
        jdbc.update("DELETE FROM video_comment WHERE video_id = ?", id);
        jdbc.update("DELETE FROM video_favorite WHERE video_id = ?", id);
        jdbc.update("DELETE FROM video_history WHERE video_id = ?", id);
        jdbc.update("DELETE FROM video WHERE video_id = ?", id);
        return Map.of("ok", true);
    }

    // ------------------------------------------------------------------ ad slots
    @GetMapping("/slots")
    public List<Map<String, Object>> slots(HttpSession session) {
        Auth.requireRole(session, "SITE_ADMIN");
        return jdbc.queryForList("SELECT slot_id, slot_name, position_code, ad_format, width, height, status, sync_status, synced_at, created_at, updated_at FROM ad_slot ORDER BY created_at");
    }

    @PostMapping("/slots")
    public Map<String, Object> createSlot(@RequestBody Map<String, Object> body, HttpSession session) {
        Auth.requireRole(session, "SITE_ADMIN");
        String id = optional(body.get("slot_id"));
        if (id == null) {
            id = Ids.next("slt");
        } else if (count("SELECT COUNT(*) FROM ad_slot WHERE slot_id = ?", id) > 0) {
            throw new ApiException(409, "广告位标识已存在");
        }
        LocalDateTime now = TimeUtils.now();
        jdbc.update("INSERT INTO ad_slot(slot_id, slot_name, position_code, ad_format, width, height, status, sync_status, created_at, updated_at) VALUES (?, ?, ?, 'IMAGE_TEXT', ?, ?, 'ENABLED', 'PENDING', ?, ?)",
                id, text(body.get("slot_name"), "广告位名称"), optional(body.get("position_code")),
                integerOrNull(body.get("width")), integerOrNull(body.get("height")), now, now);
        syncQuietly(id);
        return slotRow(id);
    }

    @PutMapping("/slots/{id}")
    public Map<String, Object> updateSlot(@PathVariable("id") String id, @RequestBody Map<String, Object> body, HttpSession session) {
        Auth.requireRole(session, "SITE_ADMIN");
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT * FROM ad_slot WHERE slot_id = ?", id);
        if (rows.isEmpty()) {
            throw new ApiException(404, "广告位不存在");
        }
        Map<String, Object> current = rows.get(0);
        String status = optional(body.get("status"));
        if (status == null) {
            status = String.valueOf(current.get("status"));
        }
        if (!"ENABLED".equals(status) && !"DISABLED".equals(status)) {
            throw new ApiException("广告位状态只能是 ENABLED 或 DISABLED");
        }
        String name = optional(body.get("slot_name"));
        if (name == null) {
            name = String.valueOf(current.get("slot_name"));
        }
        jdbc.update("UPDATE ad_slot SET slot_name = ?, position_code = ?, status = ?, sync_status = 'PENDING', updated_at = ? WHERE slot_id = ?",
                name, body.containsKey("position_code") ? optional(body.get("position_code")) : current.get("position_code"), status, TimeUtils.now(), id);
        syncQuietly(id);
        return slotRow(id);
    }

    @PostMapping("/slots/{id}/sync")
    public Map<String, Object> syncSlot(@PathVariable("id") String id, HttpSession session) {
        Auth.requireRole(session, "SITE_ADMIN");
        adService.syncSlot(id);
        return Map.of("ok", true);
    }

    @DeleteMapping("/slots/{id}")
    public Map<String, Object> deleteSlot(@PathVariable("id") String id, HttpSession session) {
        Auth.requireRole(session, "SITE_ADMIN");
        if (count("SELECT COUNT(*) FROM ad_slot WHERE slot_id = ?", id) == 0) {
            throw new ApiException(404, "广告位不存在");
        }
        jdbc.update("DELETE FROM ad_slot WHERE slot_id = ?", id);
        return Map.of("ok", true);
    }

    // ------------------------------------------------------------------ revenue statistics
    @GetMapping("/stats")
    public Map<String, Object> stats(HttpSession session) {
        Auth.requireRole(session, "SITE_ADMIN");
        Map<String, Object> result = new LinkedHashMap<>();
        try {
            Map<String, Object> data = adHubClient.mediaStats();
            if (data != null) {
                result.putAll(data);
            }
            result.put("available", true);
        } catch (Exception ex) {
            log.warn("Media stats unavailable: {}", ex.getMessage());
            result.put("available", false);
            result.put("message", "广告平台收益数据暂不可用");
        }
        result.putIfAbsent("impressions", 0);
        result.putIfAbsent("clicks", 0);
        result.putIfAbsent("gross", 0);
        result.putIfAbsent("income", 0);
        result.putIfAbsent("commission", 0);
        result.putIfAbsent("slots", 0);
        result.putIfAbsent("trend", List.of());
        return result;
    }

    // ------------------------------------------------------------------ helpers
    private Map<String, Object> videoRow(String id) {
        return jdbc.queryForMap("SELECT video_id, title, summary, video_url, content, cover_url, content_category, status, push_home, published_at, created_at, updated_at FROM video WHERE video_id = ?", id);
    }

    private Map<String, Object> slotRow(String id) {
        return jdbc.queryForMap("SELECT slot_id, slot_name, position_code, ad_format, width, height, status, sync_status, synced_at, created_at, updated_at FROM ad_slot WHERE slot_id = ?", id);
    }

    private void syncQuietly(String slotId) {
        try {
            adService.syncSlot(slotId);
        } catch (Exception ex) {
            log.warn("Slot sync failed slot={}: {}", slotId, ex.getMessage());
        }
    }

    private static String title(Object value) {
        String title = text(value, "标题");
        if (title.length() > 150) {
            throw new ApiException("标题不能超过 150 个字符");
        }
        return title;
    }

    private static String summary(Object value) {
        String summary = text(value, "摘要");
        if (summary.length() > 500) {
            throw new ApiException("摘要不能超过 500 个字符");
        }
        return summary;
    }

    private static String url(Object value, String label) {
        String url = text(value, label);
        if (url.length() > 500) {
            throw new ApiException(label + "不能超过 500 个字符");
        }
        return url;
    }

    private static String category(Object value) {
        String category = text(value, "分类").toUpperCase();
        if (!CATEGORIES.contains(category)) {
            throw new ApiException("分类不正确");
        }
        return category;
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

    private static Integer integerOrNull(Object value) {
        if (value == null || String.valueOf(value).isBlank()) {
            return null;
        }
        try {
            return Integer.parseInt(String.valueOf(value));
        } catch (Exception ex) {
            throw new ApiException("数字格式不正确");
        }
    }

    private static boolean flag(Object value) {
        if (value == null) {
            return false;
        }
        if (value instanceof Boolean) {
            return (Boolean) value;
        }
        String text = String.valueOf(value).trim();
        return "true".equalsIgnoreCase(text) || "1".equals(text) || "yes".equalsIgnoreCase(text);
    }

    private int count(String sql, Object... args) {
        Integer value = jdbc.queryForObject(sql, Integer.class, args);
        return value == null ? 0 : value;
    }
}
