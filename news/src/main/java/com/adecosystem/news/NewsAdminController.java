package com.adecosystem.news;

import java.io.InputStream;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.adecosystem.common.ApiException;
import com.adecosystem.common.Auth;
import com.adecosystem.common.Ids;
import com.adecosystem.common.TimeUtils;

@RestController
@RequestMapping("/api/admin")
public class NewsAdminController {

    private static final Logger log = LoggerFactory.getLogger(NewsAdminController.class);

    private final JdbcTemplate jdbc;
    private final NewsAdService adService;
    private final String adhubBaseUrl;

    public NewsAdminController(JdbcTemplate jdbc, NewsAdService adService,
                               @Value("${app.adhub.base-url}") String adhubBaseUrl) {
        this.jdbc = jdbc;
        this.adService = adService;
        this.adhubBaseUrl = adhubBaseUrl;
    }

    @GetMapping("/me")
    public Map<String, Object> me(HttpSession session) {
        requireAdmin(session);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("adminId", Auth.adminId(session));
        data.put("name", Auth.adminName(session));
        data.put("role", "SITE_ADMIN");
        return data;
    }

    @GetMapping("/config")
    public Map<String, Object> config(HttpSession session) {
        requireAdmin(session);
        String base = adhubBaseUrl.endsWith("/") ? adhubBaseUrl.substring(0, adhubBaseUrl.length() - 1) : adhubBaseUrl;
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("adhubBaseUrl", base);
        data.put("adhubPublisherUrl", base + "/index.html?account=news_pub");
        return data;
    }

    // ------------------------------------------------------------------ 新闻管理

    @GetMapping("/articles")
    public List<Map<String, Object>> articles(HttpSession session) {
        requireAdmin(session);
        return jdbc.queryForList(
                "SELECT a.article_id, a.title, a.summary, a.content, a.cover_url, a.content_category, a.push_home, a.status, "
                        + "a.published_at, a.created_at, a.updated_at, "
                        + "(SELECT COUNT(*) FROM article_comment c WHERE c.article_id = a.article_id) AS comment_count, "
                        + "(SELECT COUNT(*) FROM article_favorite f WHERE f.article_id = a.article_id) AS favorite_count "
                        + "FROM article a ORDER BY a.created_at DESC, a.article_id DESC");
    }

    @PostMapping("/articles")
    public Map<String, Object> createArticle(@RequestBody Map<String, Object> body, HttpSession session) {
        requireAdmin(session);
        String title = text(body.get("title"), "标题", 150);
        String summary = text(body.get("summary"), "摘要", 500);
        String content = text(body.get("content"), "正文", 200000);
        String category = NewsCategories.requireCategory(body.get("content_category"));
        String coverUrl = optional(body.get("cover_url"), "封面地址", 500);
        boolean pushHome = bool(body.get("push_home"), false);
        String id = Ids.next("article");
        String now = TimeUtils.nowString();
        jdbc.update("INSERT INTO article(article_id, title, summary, content, cover_url, content_category, push_home, status, published_at, created_at, updated_at) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, 'DRAFT', NULL, ?, ?)",
                id, title, summary, content, coverUrl, category, pushHome ? 1 : 0, now, now);
        return articleRow(id);
    }

    @PutMapping("/articles/{id}")
    public Map<String, Object> updateArticle(@PathVariable("id") String id, @RequestBody Map<String, Object> body,
                                             HttpSession session) {
        requireAdmin(session);
        Map<String, Object> current = findArticle(id);
        if (current == null) {
            throw new ApiException(404, "文章不存在");
        }
        if (!"DRAFT".equals(String.valueOf(current.get("status")))) {
            throw new ApiException(409, "已发布的新闻不能再修改");
        }
        String title = text(body.get("title"), "标题", 150);
        String summary = text(body.get("summary"), "摘要", 500);
        String content = text(body.get("content"), "正文", 200000);
        String category = NewsCategories.requireCategory(body.get("content_category"));
        String coverUrl = optional(body.get("cover_url"), "封面地址", 500);
        boolean pushHome = body.containsKey("push_home")
                ? bool(body.get("push_home"), false)
                : bool(current.get("push_home"), false);
        jdbc.update("UPDATE article SET title = ?, summary = ?, content = ?, cover_url = ?, content_category = ?, push_home = ?, updated_at = ? "
                        + "WHERE article_id = ? AND status = 'DRAFT'",
                title, summary, content, coverUrl, category, pushHome ? 1 : 0, TimeUtils.nowString(), id);
        return articleRow(id);
    }

    @PostMapping("/articles/{id}/publish")
    public Map<String, Object> publishArticle(@PathVariable("id") String id, HttpSession session) {
        requireAdmin(session);
        Map<String, Object> current = findArticle(id);
        if (current == null) {
            throw new ApiException(404, "文章不存在");
        }
        if ("PUBLISHED".equals(String.valueOf(current.get("status")))) {
            return articleRow(id);
        }
        if (!"DRAFT".equals(String.valueOf(current.get("status")))) {
            throw new ApiException(409, "只有草稿状态的新闻可以发布");
        }
        if (blank(current.get("title")) || blank(current.get("summary")) || blank(current.get("content"))) {
            throw new ApiException("标题、摘要和正文都不能为空");
        }
        NewsCategories.requireCategory(String.valueOf(current.get("content_category")));
        String now = TimeUtils.nowString();
        jdbc.update("UPDATE article SET status = 'PUBLISHED', published_at = ?, updated_at = ? WHERE article_id = ? AND status = 'DRAFT'",
                now, now, id);
        return articleRow(id);
    }

    @DeleteMapping("/articles/{id}")
    @Transactional
    public Map<String, Object> deleteArticle(@PathVariable("id") String id, HttpSession session) {
        requireAdmin(session);
        if (count("SELECT COUNT(*) FROM article WHERE article_id = ?", id) == 0) {
            throw new ApiException(404, "文章不存在");
        }
        jdbc.update("DELETE FROM article_comment WHERE article_id = ?", id);
        jdbc.update("DELETE FROM article_favorite WHERE article_id = ?", id);
        jdbc.update("DELETE FROM article WHERE article_id = ?", id);
        return Map.of("ok", true);
    }

    @PostMapping("/articles/import-word")
    public Map<String, Object> importWord(@RequestParam("file") MultipartFile file, HttpSession session) {
        requireAdmin(session);
        if (file == null || file.isEmpty()) {
            throw new ApiException("请选择要导入的 Word 文档");
        }
        String filename = file.getOriginalFilename();
        if (filename == null || !filename.toLowerCase(Locale.ROOT).endsWith(".docx")) {
            throw new ApiException("仅支持 .docx 格式的 Word 文档");
        }
        List<String> paragraphs;
        try (InputStream input = file.getInputStream()) {
            paragraphs = DocxTextExtractor.paragraphs(input);
        } catch (ApiException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new ApiException("Word 文件读取失败，请重新选择文件");
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("filename", filename);
        data.put("paragraphs", paragraphs);
        data.put("paragraph_count", paragraphs.size());
        data.put("content", String.join("\n\n", paragraphs));
        return data;
    }

    // ------------------------------------------------------------------ 广告位管理

    @GetMapping("/slots")
    public List<Map<String, Object>> slots(HttpSession session) {
        requireAdmin(session);
        return jdbc.queryForList(
                "SELECT slot_id, slot_name, position_code, ad_format, width, height, status, sync_status, synced_at, created_at, updated_at "
                        + "FROM ad_slot ORDER BY created_at, slot_id");
    }

    @PostMapping("/slots")
    public Map<String, Object> createSlot(@RequestBody Map<String, Object> body, HttpSession session) {
        requireAdmin(session);
        String id = Ids.next("slt");
        String name = text(body.get("slot_name"), "广告位名称", 100);
        String position = optional(body.get("position_code"), "位置代码", 50);
        String now = TimeUtils.nowString();
        jdbc.update("INSERT INTO ad_slot(slot_id, slot_name, position_code, ad_format, width, height, status, sync_status, created_at, updated_at) "
                        + "VALUES (?, ?, ?, 'IMAGE_TEXT', ?, ?, 'ENABLED', 'PENDING', ?, ?)",
                id, name, position, integerOrNull(body.get("width")), integerOrNull(body.get("height")), now, now);
        trySync(id);
        return slotRow(id);
    }

    @PutMapping("/slots/{id}")
    public Map<String, Object> updateSlot(@PathVariable("id") String id, @RequestBody Map<String, Object> body,
                                          HttpSession session) {
        requireAdmin(session);
        Map<String, Object> current = findSlot(id);
        if (current == null) {
            throw new ApiException(404, "广告位不存在");
        }
        String status = body.containsKey("status")
                ? optional(body.get("status"), "广告位状态", 20)
                : String.valueOf(current.get("status"));
        if (status == null || (!"ENABLED".equals(status) && !"DISABLED".equals(status))) {
            throw new ApiException("广告位状态只能是 ENABLED 或 DISABLED");
        }
        String name = body.containsKey("slot_name")
                ? text(body.get("slot_name"), "广告位名称", 100)
                : String.valueOf(current.get("slot_name"));
        String position = body.containsKey("position_code")
                ? optional(body.get("position_code"), "位置代码", 50)
                : (current.get("position_code") == null ? null : String.valueOf(current.get("position_code")));
        jdbc.update("UPDATE ad_slot SET slot_name = ?, position_code = ?, status = ?, sync_status = 'PENDING', updated_at = ? WHERE slot_id = ?",
                name, position, status, TimeUtils.nowString(), id);
        trySync(id);
        return slotRow(id);
    }

    @DeleteMapping("/slots/{id}")
    public Map<String, Object> deleteSlot(@PathVariable("id") String id, HttpSession session) {
        requireAdmin(session);
        if (findSlot(id) == null) {
            throw new ApiException(404, "广告位不存在");
        }
        jdbc.update("UPDATE ad_slot SET status = 'DISABLED', sync_status = 'PENDING', updated_at = ? WHERE slot_id = ?",
                TimeUtils.nowString(), id);
        boolean synced = trySync(id);
        jdbc.update("DELETE FROM ad_slot WHERE slot_id = ?", id);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("ok", true);
        data.put("synced", synced);
        return data;
    }

    @PostMapping("/slots/{id}/sync")
    public Map<String, Object> syncSlot(@PathVariable("id") String id, HttpSession session) {
        requireAdmin(session);
        adService.syncSlot(id);
        return Map.of("ok", true);
    }

    @GetMapping("/revenue")
    public Map<String, Object> revenue(HttpSession session) {
        requireAdmin(session);
        return adService.mediaStats();
    }

    private boolean trySync(String slotId) {
        try {
            adService.syncSlot(slotId);
            return true;
        } catch (Exception ex) {
            log.warn("广告位同步暂未完成 slot={}: {}", slotId, ex.getMessage());
            return false;
        }
    }

    private Map<String, Object> articleRow(String id) {
        return jdbc.queryForMap(
                "SELECT a.article_id, a.title, a.summary, a.content, a.cover_url, a.content_category, a.push_home, a.status, "
                        + "a.published_at, a.created_at, a.updated_at, "
                        + "(SELECT COUNT(*) FROM article_comment c WHERE c.article_id = a.article_id) AS comment_count, "
                        + "(SELECT COUNT(*) FROM article_favorite f WHERE f.article_id = a.article_id) AS favorite_count "
                        + "FROM article a WHERE a.article_id = ?",
                id);
    }

    private Map<String, Object> findArticle(String id) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT article_id, title, summary, content, cover_url, content_category, push_home, status FROM article WHERE article_id = ?",
                id);
        return rows.isEmpty() ? null : rows.get(0);
    }

    private Map<String, Object> slotRow(String id) {
        return jdbc.queryForMap(
                "SELECT slot_id, slot_name, position_code, ad_format, width, height, status, sync_status, synced_at, created_at, updated_at "
                        + "FROM ad_slot WHERE slot_id = ?",
                id);
    }

    private Map<String, Object> findSlot(String id) {
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT * FROM ad_slot WHERE slot_id = ?", id);
        return rows.isEmpty() ? null : rows.get(0);
    }

    private static void requireAdmin(HttpSession session) {
        Auth.requireRole(session, "SITE_ADMIN");
    }

    private int count(String sql, Object... args) {
        Integer value = jdbc.queryForObject(sql, Integer.class, args);
        return value == null ? 0 : value;
    }

    private static String text(Object value, String label, int maxLength) {
        if (value == null || String.valueOf(value).isBlank()) {
            throw new ApiException(label + "不能为空");
        }
        return checked(String.valueOf(value).trim(), label, maxLength);
    }

    private static String optional(Object value, String label, int maxLength) {
        if (value == null || String.valueOf(value).isBlank()) {
            return null;
        }
        return checked(String.valueOf(value).trim(), label, maxLength);
    }

    private static String checked(String value, String label, int maxLength) {
        if (value.length() > maxLength) {
            throw new ApiException(label + "不能超过 " + maxLength + " 个字符");
        }
        return value;
    }

    private static boolean bool(Object value, boolean fallback) {
        if (value == null) {
            return fallback;
        }
        if (value instanceof Boolean) {
            return (Boolean) value;
        }
        if (value instanceof Number) {
            return ((Number) value).intValue() != 0;
        }
        String text = String.valueOf(value).trim().toLowerCase(Locale.ROOT);
        if (text.isEmpty()) {
            return fallback;
        }
        return "true".equals(text) || "1".equals(text) || "yes".equals(text) || "on".equals(text) || "是".equals(text);
    }

    private static Integer integerOrNull(Object value) {
        if (value == null || String.valueOf(value).isBlank()) {
            return null;
        }
        try {
            return Integer.parseInt(String.valueOf(value).trim());
        } catch (Exception ex) {
            throw new ApiException("数字格式不正确");
        }
    }

    private static boolean blank(Object value) {
        return value == null || String.valueOf(value).isBlank();
    }
}
