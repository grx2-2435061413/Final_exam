package com.adecosystem.video;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.servlet.http.HttpSession;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.adecosystem.common.ApiException;
import com.adecosystem.common.Auth;
import com.adecosystem.common.Ids;
import com.adecosystem.common.TimeUtils;

@RestController
@RequestMapping("/api")
public class VideoContentController {

    private static final String VIDEO_FIELDS = "video_id, title, summary, video_url, cover_url, content_category, status, push_home, published_at";

    private final JdbcTemplate jdbc;

    public VideoContentController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping("/videos")
    public List<Map<String, Object>> videos(@RequestParam(value = "category", required = false) String category,
                                            @RequestParam(value = "keyword", required = false) String keyword) {
        StringBuilder sql = new StringBuilder("SELECT " + VIDEO_FIELDS + " FROM video WHERE status = 'PUBLISHED'");
        List<Object> args = new ArrayList<>();
        boolean hasCategory = category != null && !category.isBlank();
        boolean hasKeyword = keyword != null && !keyword.isBlank();
        if (hasCategory) {
            sql.append(" AND content_category = ?");
            args.add(category.trim().toUpperCase());
        }
        if (hasKeyword) {
            sql.append(" AND (title LIKE ? OR summary LIKE ?)");
            String pattern = "%" + keyword.trim() + "%";
            args.add(pattern);
            args.add(pattern);
        }
        if (!hasCategory && !hasKeyword) {
            sql.append(" ORDER BY push_home DESC, published_at DESC");
        } else {
            sql.append(" ORDER BY published_at DESC");
        }
        return jdbc.queryForList(sql.toString(), args.toArray());
    }

    @GetMapping("/videos/{id}")
    public Map<String, Object> video(@PathVariable("id") String id, HttpSession session) {
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT " + VIDEO_FIELDS + ", content FROM video WHERE video_id = ? AND status = 'PUBLISHED'", id);
        if (rows.isEmpty()) {
            throw new ApiException(404, "视频不存在或已下架");
        }
        String uid = Auth.uid(session);
        if (uid != null) {
            jdbc.update("INSERT INTO video_history(uid, video_id, watched_at) VALUES (?, ?, ?) ON DUPLICATE KEY UPDATE watched_at = VALUES(watched_at)",
                    uid, id, TimeUtils.now());
        }
        Map<String, Object> data = new LinkedHashMap<>(rows.get(0));
        data.put("favorited", uid != null && count("SELECT COUNT(*) FROM video_favorite WHERE uid = ? AND video_id = ?", uid, id) > 0);
        data.put("favorite_count", count("SELECT COUNT(*) FROM video_favorite WHERE video_id = ?", id));
        data.put("comment_count", count("SELECT COUNT(*) FROM video_comment WHERE video_id = ?", id));
        return data;
    }

    @GetMapping("/videos/{id}/related")
    public List<Map<String, Object>> related(@PathVariable("id") String id) {
        List<Map<String, Object>> current = jdbc.queryForList("SELECT content_category FROM video WHERE video_id = ? AND status = 'PUBLISHED'", id);
        if (current.isEmpty()) {
            throw new ApiException(404, "视频不存在或已下架");
        }
        Object category = current.get(0).get("content_category");
        if (category == null) {
            return jdbc.queryForList("SELECT " + VIDEO_FIELDS + " FROM video WHERE status = 'PUBLISHED' AND video_id <> ? ORDER BY published_at DESC LIMIT 6", id);
        }
        return jdbc.queryForList("SELECT " + VIDEO_FIELDS + " FROM video WHERE status = 'PUBLISHED' AND video_id <> ? ORDER BY (content_category = ?) DESC, published_at DESC LIMIT 6",
                id, String.valueOf(category));
    }

    @GetMapping("/videos/{id}/comments")
    public List<Map<String, Object>> comments(@PathVariable("id") String id) {
        requirePublished(id);
        return jdbc.queryForList("SELECT comment_id, video_id, uid, nickname, content, created_at FROM video_comment WHERE video_id = ? ORDER BY created_at DESC, comment_id DESC", id);
    }

    @PostMapping("/videos/{id}/comments")
    public Map<String, Object> addComment(@PathVariable("id") String id, @RequestBody Map<String, Object> body, HttpSession session) {
        requirePublished(id);
        String content = text(body.get("content"), "评论内容");
        if (content.length() > 500) {
            throw new ApiException("评论内容不能超过 500 个字符");
        }
        String uid = Auth.uid(session);
        if (uid == null) {
            throw new ApiException(401, "请先登录");
        }
        String commentId = Ids.next("cmt");
        LocalDateTime now = TimeUtils.now();
        jdbc.update("INSERT INTO video_comment(comment_id, video_id, uid, nickname, content, created_at) VALUES (?, ?, ?, ?, ?, ?)",
                commentId, id, uid, Auth.nickname(session), content, now);
        return jdbc.queryForMap("SELECT comment_id, video_id, uid, nickname, content, created_at FROM video_comment WHERE comment_id = ?", commentId);
    }

    @PostMapping("/videos/{id}/favorite")
    public Map<String, Object> toggleFavorite(@PathVariable("id") String id, HttpSession session) {
        requirePublished(id);
        String uid = Auth.uid(session);
        if (uid == null) {
            throw new ApiException(401, "请先登录");
        }
        boolean favorited;
        if (count("SELECT COUNT(*) FROM video_favorite WHERE uid = ? AND video_id = ?", uid, id) > 0) {
            jdbc.update("DELETE FROM video_favorite WHERE uid = ? AND video_id = ?", uid, id);
            favorited = false;
        } else {
            jdbc.update("INSERT INTO video_favorite(uid, video_id, created_at) VALUES (?, ?, ?)", uid, id, TimeUtils.now());
            favorited = true;
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("favorited", favorited);
        data.put("favorite_count", count("SELECT COUNT(*) FROM video_favorite WHERE video_id = ?", id));
        return data;
    }

    @GetMapping("/favorites")
    public List<Map<String, Object>> favorites(HttpSession session) {
        String uid = Auth.uid(session);
        if (uid == null) {
            throw new ApiException(401, "请先登录");
        }
        return jdbc.queryForList("SELECT v.video_id, v.title, v.summary, v.video_url, v.cover_url, v.content_category, v.published_at, f.created_at AS favorited_at FROM video_favorite f JOIN video v ON v.video_id = f.video_id WHERE f.uid = ? AND v.status = 'PUBLISHED' ORDER BY f.created_at DESC",
                uid);
    }

    @GetMapping("/history")
    public List<Map<String, Object>> history(HttpSession session) {
        String uid = Auth.uid(session);
        if (uid == null) {
            throw new ApiException(401, "请先登录");
        }
        LocalDateTime cutoff = TimeUtils.now().minusDays(7);
        return jdbc.queryForList("SELECT v.video_id, v.title, v.summary, v.video_url, v.cover_url, v.content_category, v.published_at, h.watched_at FROM video_history h JOIN video v ON v.video_id = h.video_id WHERE h.uid = ? AND h.watched_at >= ? AND v.status = 'PUBLISHED' ORDER BY h.watched_at DESC",
                uid, cutoff);
    }

    private void requirePublished(String id) {
        if (count("SELECT COUNT(*) FROM video WHERE video_id = ? AND status = 'PUBLISHED'", id) == 0) {
            throw new ApiException(404, "视频不存在或已下架");
        }
    }

    private int count(String sql, Object... args) {
        Integer value = jdbc.queryForObject(sql, Integer.class, args);
        return value == null ? 0 : value;
    }

    private static String text(Object value, String label) {
        if (value == null || String.valueOf(value).isBlank()) {
            throw new ApiException(label + "不能为空");
        }
        return String.valueOf(value).trim();
    }
}
