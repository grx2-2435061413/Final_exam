package com.adecosystem.video;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.servlet.http.HttpSession;

import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.adecosystem.common.ApiException;
import com.adecosystem.common.Auth;
import com.adecosystem.common.Ids;
import com.adecosystem.common.TimeUtils;

@RestController
@RequestMapping("/api/admin")
public class VideoAdminController {

    private final JdbcTemplate jdbc;
    private final PasswordEncoder passwordEncoder;
    private final VideoAdService adService;

    public VideoAdminController(JdbcTemplate jdbc, PasswordEncoder passwordEncoder, VideoAdService adService) {
        this.jdbc = jdbc;
        this.passwordEncoder = passwordEncoder;
        this.adService = adService;
    }

    @PostMapping("/login")
    public Map<String, Object> login(@RequestBody Map<String, Object> body, HttpSession session) {
        String name = text(body.get("username"), "用户名");
        String password = text(body.get("password"), "密码");
        try {
            Map<String, Object> admin = jdbc.queryForMap("SELECT admin_id, display_name, password_hash, status FROM site_admin WHERE login_name = ?", name);
            if (!"ACTIVE".equals(String.valueOf(admin.get("status"))) || !passwordEncoder.matches(password, String.valueOf(admin.get("password_hash")))) {
                throw new ApiException(401, "用户名或密码错误");
            }
            session.setAttribute("adminId", admin.get("admin_id"));
            session.setAttribute("adminRole", "SITE_ADMIN");
            session.setAttribute("adminName", admin.get("display_name"));
            return Map.of("adminId", admin.get("admin_id"), "name", admin.get("display_name"), "role", "SITE_ADMIN");
        } catch (EmptyResultDataAccessException ex) {
            throw new ApiException(401, "用户名或密码错误");
        }
    }

    @GetMapping("/me")
    public Map<String, Object> me(HttpSession session) {
        Auth.requireRole(session, "SITE_ADMIN");
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("adminId", Auth.adminId(session));
        data.put("name", session.getAttribute("adminName"));
        data.put("role", "SITE_ADMIN");
        return data;
    }

    @PostMapping("/logout")
    public Map<String, Object> logout(HttpSession session) {
        session.invalidate();
        return Map.of("ok", true);
    }

    @GetMapping("/videos")
    public List<Map<String, Object>> videos(HttpSession session) {
        Auth.requireRole(session, "SITE_ADMIN");
        return jdbc.queryForList("SELECT video_id, title, summary, video_url, content, cover_url, content_category, status, published_at, created_at, updated_at FROM video ORDER BY created_at DESC");
    }

    @PostMapping("/videos")
    public Map<String, Object> createVideo(@RequestBody Map<String, Object> body, HttpSession session) {
        Auth.requireRole(session, "SITE_ADMIN");
        String id = Ids.next("video");
        String status = optional(body.get("status"));
        if (status == null) status = "DRAFT";
        if (!"DRAFT".equals(status) && !"PUBLISHED".equals(status) && !"OFFLINE".equals(status)) {
            throw new ApiException("视频状态只能是 DRAFT、PUBLISHED 或 OFFLINE");
        }
        jdbc.update("INSERT INTO video(video_id, title, summary, video_url, content, cover_url, content_category, status, published_at, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                id, text(body.get("title"), "标题"), optional(body.get("summary")), text(body.get("video_url"), "视频地址"), optional(body.get("content")),
                optional(body.get("cover_url")), optional(body.get("content_category")), status,
                "PUBLISHED".equals(status) ? TimeUtils.now() : null, TimeUtils.now(), TimeUtils.now());
        return jdbc.queryForMap("SELECT video_id, title, summary, video_url, content, cover_url, content_category, status, published_at FROM video WHERE video_id = ?", id);
    }

    @PutMapping("/videos/{id}")
    public Map<String, Object> updateVideo(@PathVariable("id") String id, @RequestBody Map<String, Object> body, HttpSession session) {
        Auth.requireRole(session, "SITE_ADMIN");
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT video_id, published_at FROM video WHERE video_id = ?", id);
        if (rows.isEmpty()) {
            throw new ApiException(404, "视频不存在");
        }
        String status = optional(body.get("status"));
        if (status == null) status = "DRAFT";
        if (!"DRAFT".equals(status) && !"PUBLISHED".equals(status) && !"OFFLINE".equals(status)) {
            throw new ApiException("视频状态只能是 DRAFT、PUBLISHED 或 OFFLINE");
        }
        Object published = "PUBLISHED".equals(status) ? (rows.get(0).get("published_at") == null ? TimeUtils.now() : rows.get(0).get("published_at")) : null;
        jdbc.update("UPDATE video SET title = ?, summary = ?, video_url = ?, content = ?, cover_url = ?, content_category = ?, status = ?, published_at = ?, updated_at = ? WHERE video_id = ?",
                text(body.get("title"), "标题"), optional(body.get("summary")), text(body.get("video_url"), "视频地址"), optional(body.get("content")),
                optional(body.get("cover_url")), optional(body.get("content_category")), status, published, TimeUtils.now(), id);
        return jdbc.queryForMap("SELECT video_id, title, summary, video_url, content, cover_url, content_category, status, published_at FROM video WHERE video_id = ?", id);
    }

    @GetMapping("/slots")
    public List<Map<String, Object>> slots(HttpSession session) {
        Auth.requireRole(session, "SITE_ADMIN");
        return jdbc.queryForList("SELECT slot_id, slot_name, position_code, ad_format, width, height, status, sync_status, synced_at FROM ad_slot ORDER BY created_at");
    }

    @PostMapping("/slots")
    public Map<String, Object> createSlot(@RequestBody Map<String, Object> body, HttpSession session) {
        Auth.requireRole(session, "SITE_ADMIN");
        String id = Ids.next("slt");
        jdbc.update("INSERT INTO ad_slot(slot_id, slot_name, position_code, ad_format, width, height, status, sync_status, created_at, updated_at) VALUES (?, ?, ?, 'IMAGE_TEXT', ?, ?, 'ENABLED', 'PENDING', ?, ?)",
                id, text(body.get("slot_name"), "广告位名称"), optional(body.get("position_code")), integerOrNull(body.get("width")), integerOrNull(body.get("height")), TimeUtils.now(), TimeUtils.now());
        return jdbc.queryForMap("SELECT slot_id, slot_name, position_code, status, sync_status FROM ad_slot WHERE slot_id = ?", id);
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
        if (status == null) status = String.valueOf(current.get("status"));
        if (!"ENABLED".equals(status) && !"DISABLED".equals(status)) {
            throw new ApiException("广告位状态只能是 ENABLED 或 DISABLED");
        }
        String name = optional(body.get("slot_name"));
        if (name == null) name = String.valueOf(current.get("slot_name"));
        jdbc.update("UPDATE ad_slot SET slot_name = ?, position_code = ?, status = ?, sync_status = 'PENDING', updated_at = ? WHERE slot_id = ?",
                name, body.containsKey("position_code") ? optional(body.get("position_code")) : current.get("position_code"), status, TimeUtils.now(), id);
        return jdbc.queryForMap("SELECT slot_id, slot_name, position_code, status, sync_status FROM ad_slot WHERE slot_id = ?", id);
    }

    @PostMapping("/slots/{id}/sync")
    public Map<String, Object> syncSlot(@PathVariable("id") String id, HttpSession session) {
        Auth.requireRole(session, "SITE_ADMIN");
        adService.syncSlot(id);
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

    private static Integer integerOrNull(Object value) {
        if (value == null || String.valueOf(value).isBlank()) return null;
        try {
            return Integer.parseInt(String.valueOf(value));
        } catch (Exception ex) {
            throw new ApiException("数字格式不正确");
        }
    }
}

