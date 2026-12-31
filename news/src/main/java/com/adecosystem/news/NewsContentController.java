package com.adecosystem.news;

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
public class NewsContentController {

    private static final String ARTICLE_COLUMNS = "article_id, title, summary, cover_url, content_category, push_home, published_at, created_at";

    private final JdbcTemplate jdbc;

    public NewsContentController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * 新闻列表：首页仅返回已发布且 push_home=1 的新闻，其余分类返回该分类下的已发布新闻。
     */
    @GetMapping("/articles")
    public Map<String, Object> articles(@RequestParam(value = "category", required = false) String category,
                                        @RequestParam(value = "keyword", required = false) String keyword,
                                        @RequestParam(value = "page", required = false, defaultValue = "1") int page,
                                        @RequestParam(value = "size", required = false, defaultValue = "8") int size) {
        String categoryCode;
        if (category == null || category.isBlank()) {
            categoryCode = NewsCategories.HOME;
        } else {
            categoryCode = NewsCategories.normalize(category);
            if (categoryCode == null) {
                throw new ApiException("新闻分类不存在");
            }
        }
        boolean home = NewsCategories.HOME.equals(categoryCode);
        int currentPage = Math.max(1, page);
        int pageSize = Math.max(1, Math.min(30, size));

        StringBuilder where = new StringBuilder(" WHERE status = 'PUBLISHED'");
        List<Object> args = new ArrayList<>();
        if (home) {
            where.append(" AND push_home = 1");
        } else {
            where.append(" AND content_category = ?");
            args.add(categoryCode);
        }
        String kw = keyword == null ? "" : keyword.trim();
        if (!kw.isEmpty()) {
            String like = "%" + escapeLike(kw) + "%";
            where.append(" AND (title LIKE ? ESCAPE '!' OR IFNULL(summary, '') LIKE ? ESCAPE '!' OR content LIKE ? ESCAPE '!')");
            args.add(like);
            args.add(like);
            args.add(like);
        }

        Integer totalValue = jdbc.queryForObject("SELECT COUNT(*) FROM article" + where, Integer.class, args.toArray());
        int total = totalValue == null ? 0 : totalValue;

        List<Object> listArgs = new ArrayList<>(args);
        listArgs.add(pageSize);
        listArgs.add((currentPage - 1) * pageSize);
        List<Map<String, Object>> items = jdbc.queryForList(
                "SELECT " + ARTICLE_COLUMNS + " FROM article" + where + " ORDER BY published_at DESC, created_at DESC, article_id DESC LIMIT ? OFFSET ?",
                listArgs.toArray());

        for (Map<String, Object> item : items) {
            String code = item.get("content_category") == null ? null : String.valueOf(item.get("content_category"));
            item.put("category_name", NewsCategories.label(code));
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("category", categoryCode);
        result.put("items", items);
        result.put("total", total);
        result.put("page", currentPage);
        result.put("size", pageSize);
        result.put("pages", total == 0 ? 0 : (total + pageSize - 1) / pageSize);
        return result;
    }

    @GetMapping("/articles/{id}")
    public Map<String, Object> article(@PathVariable("id") String id, HttpSession session) {
        Map<String, Object> article = requirePublishedArticle(id);
        String uid = requireUid(session);
        String code = article.get("content_category") == null ? null : String.valueOf(article.get("content_category"));
        article.put("category_name", NewsCategories.label(code));
        article.put("context_category", NewsCategories.adContext(code));
        article.put("comment_count", count("SELECT COUNT(*) FROM article_comment WHERE article_id = ?", id));
        article.put("favorite_count", count("SELECT COUNT(*) FROM article_favorite WHERE article_id = ?", id));
        article.put("favorited", count("SELECT COUNT(*) FROM article_favorite WHERE article_id = ? AND uid = ?", id, uid) > 0);
        return article;
    }

    @GetMapping("/articles/{id}/comments")
    public List<Map<String, Object>> comments(@PathVariable("id") String id, HttpSession session) {
        requireUid(session);
        requirePublishedArticle(id);
        return jdbc.queryForList(
                "SELECT comment_id, article_id, uid, nickname, content, created_at FROM article_comment WHERE article_id = ? ORDER BY created_at DESC, comment_id DESC",
                id);
    }

    @PostMapping("/articles/{id}/comments")
    public Map<String, Object> addComment(@PathVariable("id") String id, @RequestBody Map<String, Object> body,
                                          HttpSession session) {
        String uid = requireUid(session);
        requirePublishedArticle(id);
        String content = text(body.get("content"), "评论内容");
        if (content.length() > 500) {
            throw new ApiException("评论内容不能超过 500 个字符");
        }
        String commentId = Ids.next("cmt");
        String nickname = Auth.nickname(session);
        jdbc.update("INSERT INTO article_comment(comment_id, article_id, uid, nickname, content, created_at) VALUES (?, ?, ?, ?, ?, ?)",
                commentId, id, uid, nickname, content, TimeUtils.now());
        return jdbc.queryForMap("SELECT comment_id, article_id, uid, nickname, content, created_at FROM article_comment WHERE comment_id = ?", commentId);
    }

    @GetMapping("/articles/{id}/favorite")
    public Map<String, Object> favoriteState(@PathVariable("id") String id, HttpSession session) {
        String uid = requireUid(session);
        requirePublishedArticle(id);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("favorited", count("SELECT COUNT(*) FROM article_favorite WHERE article_id = ? AND uid = ?", id, uid) > 0);
        return result;
    }

    @PostMapping("/articles/{id}/favorite")
    public Map<String, Object> toggleFavorite(@PathVariable("id") String id, HttpSession session) {
        String uid = requireUid(session);
        requirePublishedArticle(id);
        boolean favorited;
        int deleted = jdbc.update("DELETE FROM article_favorite WHERE article_id = ? AND uid = ?", id, uid);
        if (deleted == 0) {
            jdbc.update("INSERT INTO article_favorite(article_id, uid, created_at) VALUES (?, ?, ?)", id, uid, TimeUtils.now());
            favorited = true;
        } else {
            favorited = false;
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("favorited", favorited);
        result.put("favorite_count", count("SELECT COUNT(*) FROM article_favorite WHERE article_id = ?", id));
        return result;
    }

    @GetMapping("/favorites")
    public List<Map<String, Object>> favorites(HttpSession session) {
        String uid = requireUid(session);
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT a.article_id, a.title, a.summary, a.cover_url, a.content_category, a.published_at, f.created_at AS favorited_at "
                        + "FROM article_favorite f JOIN article a ON a.article_id = f.article_id "
                        + "WHERE f.uid = ? AND a.status = 'PUBLISHED' ORDER BY f.created_at DESC",
                uid);
        for (Map<String, Object> row : rows) {
            String code = row.get("content_category") == null ? null : String.valueOf(row.get("content_category"));
            row.put("category_name", NewsCategories.label(code));
        }
        return rows;
    }

    private Map<String, Object> requirePublishedArticle(String id) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT article_id, title, summary, content, cover_url, content_category, push_home, status, published_at, created_at, updated_at "
                        + "FROM article WHERE article_id = ? AND status = 'PUBLISHED'",
                id);
        if (rows.isEmpty()) {
            throw new ApiException(404, "文章不存在或已下架");
        }
        return new LinkedHashMap<>(rows.get(0));
    }

    private static String requireUid(HttpSession session) {
        String uid = Auth.uid(session);
        if (uid == null || uid.isBlank()) {
            throw new ApiException(401, "请先登录");
        }
        return uid;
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

    private static String escapeLike(String value) {
        return value.replace("!", "!!").replace("%", "!%").replace("_", "!_");
    }
}
