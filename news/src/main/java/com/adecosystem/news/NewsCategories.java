package com.adecosystem.news;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import com.adecosystem.common.ApiException;

/**
 * 新闻分类与广告上下文类目的统一映射。
 */
public final class NewsCategories {

    public static final String HOME = "HOME";

    private static final Map<String, String> LABELS = new LinkedHashMap<>();
    private static final Map<String, String> AD_CONTEXT = new LinkedHashMap<>();
    private static final Map<String, String> ALIASES = new LinkedHashMap<>();

    static {
        LABELS.put("TECH", "科技");
        LABELS.put("EDU", "教育");
        LABELS.put("FINANCE", "财经");
        LABELS.put("INTL", "国际");
        LABELS.put("SPORTS", "体育");
        LABELS.put("ENT", "娱乐");

        AD_CONTEXT.put("TECH", "DIGITAL");
        AD_CONTEXT.put("EDU", "BOOKS");
        AD_CONTEXT.put("FINANCE", "BOOKS");
        AD_CONTEXT.put("INTL", "BOOKS");
        AD_CONTEXT.put("SPORTS", "SPORTS");
        AD_CONTEXT.put("ENT", "FOOD");

        // 兼容 V2 使用过的中文分类名，便于旧数据平滑迁移。
        for (Map.Entry<String, String> entry : LABELS.entrySet()) {
            ALIASES.put(entry.getValue(), entry.getKey());
        }
        ALIASES.put("首页", HOME);
        ALIASES.put("运动", "SPORTS");
        ALIASES.put("生活", "ENT");
        ALIASES.put("旅行", "INTL");
        ALIASES.put("阅读", "EDU");
        ALIASES.put("美食", "ENT");
    }

    private NewsCategories() {
    }

    public static Set<String> codes() {
        return LABELS.keySet();
    }

    public static String label(String code) {
        if (code == null) {
            return "";
        }
        return LABELS.getOrDefault(code.toUpperCase(), code);
    }

    public static String adContext(String code) {
        if (code == null) {
            return null;
        }
        return AD_CONTEXT.get(code.toUpperCase());
    }

    /**
     * 返回规范化后的分类编码；无法识别时返回 null。
     */
    public static String normalize(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String value = raw.trim();
        String alias = ALIASES.get(value);
        if (alias != null) {
            return alias;
        }
        value = value.toUpperCase();
        if (HOME.equals(value) || LABELS.containsKey(value)) {
            return value;
        }
        return null;
    }

    public static String requireCategory(Object raw) {
        String value = normalize(raw == null ? null : String.valueOf(raw));
        if (value == null || HOME.equals(value)) {
            throw new ApiException("请选择有效的新闻分类");
        }
        return value;
    }
}
