package com.adecosystem.video;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.servlet.http.HttpSession;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.adecosystem.common.ApiException;
import com.adecosystem.common.Auth;

@RestController
@RequestMapping("/api")
public class VideoContentController {

    private final JdbcTemplate jdbc;

    public VideoContentController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping("/me")
    public Map<String, Object> me(HttpSession session) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("uid", Auth.uid(session));
        data.put("nickname", Auth.nickname(session));
        return data;
    }

    @GetMapping("/videos")
    public List<Map<String, Object>> videos(@RequestParam(value = "category", required = false) String category,
                                              @RequestParam(value = "keyword", required = false) String keyword) {
        String sql = "SELECT video_id, title, summary, video_url, cover_url, content_category, published_at FROM video WHERE status = 'PUBLISHED'";
        java.util.List<Object> args = new java.util.ArrayList<>();
        if (category != null && !category.isBlank()) {
            sql += " AND content_category = ?";
            args.add(category);
        }
        if (keyword != null && !keyword.isBlank()) {
            sql += " AND title LIKE ?";
            args.add("%" + keyword.trim() + "%");
        }
        sql += " ORDER BY published_at DESC";
        return jdbc.queryForList(sql, args.toArray());
    }

    @GetMapping("/videos/{id}")
    public Map<String, Object> video(@PathVariable("id") String id) {
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT video_id, title, summary, video_url, content, cover_url, content_category, published_at FROM video WHERE video_id = ? AND status = 'PUBLISHED'", id);
        if (rows.isEmpty()) {
            throw new ApiException(404, "视频不存在或已下架");
        }
        return rows.get(0);
    }
}

