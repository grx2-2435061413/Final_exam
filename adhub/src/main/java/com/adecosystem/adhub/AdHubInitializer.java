package com.adecosystem.adhub;

import java.math.BigDecimal;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import com.adecosystem.common.TimeUtils;

@Component
public class AdHubInitializer implements CommandLineRunner {

    private final JdbcTemplate jdbc;
    private final PasswordEncoder passwordEncoder;
    private final String adBaseUrl;
    private final String shopBaseUrl;

    public AdHubInitializer(JdbcTemplate jdbc, PasswordEncoder passwordEncoder,
                            @Value("${app.adhub.base-url}") String adBaseUrl,
                            @Value("${app.shop.base-url}") String shopBaseUrl) {
        this.jdbc = jdbc;
        this.passwordEncoder = passwordEncoder;
        this.adBaseUrl = adBaseUrl;
        this.shopBaseUrl = shopBaseUrl;
    }

    @Override
    public void run(String... args) {
        seedAdminsAndMembers();
        seedCategories();
        seedConfigs();
        seedDemoAds();
    }

    private void seedAdminsAndMembers() {
        if (count("SELECT COUNT(*) FROM platform_admin WHERE login_name = 'admin'") == 0) {
            jdbc.update("INSERT INTO platform_admin(admin_id, login_name, password_hash, display_name, status, created_at) VALUES ('admin_platform', 'admin', ?, '平台管理员', 'ACTIVE', ?)",
                    passwordEncoder.encode("123456"), TimeUtils.now());
        }
        seedMember("member_shop", "ECOMMERCE", "简购商城", shopBaseUrl, "shop-app", "shop-secret", "advertiser", "ADVERTISER", "电商广告投放商");
        seedMember("member_news", "MEDIA", "新闻媒体站", adBaseUrl.replace("/ad", "/news"), "news-app", "news-secret", "news_pub", "PUBLISHER", "新闻广告位提供者");
        seedMember("member_video", "MEDIA", "视频媒体站", adBaseUrl.replace("/ad", "/video"), "video-app", "video-secret", "video_pub", "PUBLISHER", "视频广告位提供者");
    }

    private void seedMember(String id, String type, String name, String siteUrl, String appId, String appSecret,
                            String loginName, String role, String displayName) {
        if (count("SELECT COUNT(*) FROM member WHERE member_id = '" + id + "'") == 0) {
            jdbc.update("INSERT IGNORE INTO member(member_id, member_type, member_name, site_url, contact_name, contact_phone, app_id, app_secret, status, created_at) VALUES (?, ?, ?, ?, ?, NULL, ?, ?, 'ACTIVE', ?)",
                    id, type, name, siteUrl, displayName, appId, appSecret, TimeUtils.now());
        }
        if (count("SELECT COUNT(*) FROM b_end_account WHERE login_name = '" + loginName + "'") == 0) {
            String accountId = "account_" + loginName;
            jdbc.update("INSERT IGNORE INTO b_end_account(account_id, member_id, login_name, password_hash, role, status, created_at) VALUES (?, ?, ?, ?, ?, 'ACTIVE', ?)",
                    accountId, id, loginName, passwordEncoder.encode("123456"), role, TimeUtils.now());
        }
    }

    private void seedCategories() {
        String[][] categories = {
                {"DIGITAL", "数码电子", "1"}, {"FASHION", "服饰鞋包", "2"}, {"BEAUTY", "美妆个护", "3"},
                {"FOOD", "食品饮料", "4"}, {"HOME", "家居日用", "5"}, {"SPORTS", "运动户外", "6"},
                {"BOOKS", "图书文创", "7"}, {"OTHER", "其他", "8"}
        };
        for (String[] c : categories) {
            jdbc.update("INSERT IGNORE INTO category(category_code, category_name, sort_no, enabled) VALUES (?, ?, ?, 1)", c[0], c[1], Integer.parseInt(c[2]));
        }
    }

    private void seedConfigs() {
        jdbc.update("INSERT IGNORE INTO platform_config(config_key, config_value, description, updated_at) VALUES ('commission_rate', '0.10', '平台服务费率', ?)", TimeUtils.now());
        jdbc.update("INSERT IGNORE INTO platform_config(config_key, config_value, description, updated_at) VALUES ('click_valid_minutes', '30', '点击有效时间窗口（分钟）', ?)", TimeUtils.now());
    }

    private void seedDemoAds() {
        seedAd("ad_sports_demo", "运动跑鞋推广", "轻量缓震跑鞋", "适合日常慢跑和通勤，轻量回弹，透气网面。",
                "SPORTS", "CPC", "1.000000", "1000.00", "200.00",
                shopBaseUrl + "/product.html?id=p_sports_shoes");
        seedAd("ad_beauty_demo", "美妆口红推广", "丝绒雾面口红", "轻薄显色，日常通勤妆容，秋冬氛围感。",
                "BEAUTY", "CPM", "20.000000", "1000.00", "200.00",
                shopBaseUrl + "/product.html?id=p_beauty_lipstick");
    }

    private void seedAd(String id, String adName, String title, String description, String category, String mode,
                        String bid, String totalBudget, String dailyBudget, String landingUrl) {
        if (count("SELECT COUNT(*) FROM ad_campaign WHERE ad_id = '" + id + "'") > 0) {
            return;
        }
        jdbc.update("INSERT IGNORE INTO ad_campaign(ad_id, member_id, created_by_account_id, ad_name, title, description, image_url, landing_url, target_category_code, billing_mode, bid, budget_total, budget_daily, start_time, end_time, audit_status, reject_reason, paused, reviewed_by, reviewed_at, created_at, updated_at) VALUES (?, 'member_shop', 'account_advertiser', ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'APPROVED', NULL, 0, 'admin_platform', ?, ?, ?)",
                id, adName, title, description, adBaseUrl + "/assets/ad-default.svg", landingUrl, category, mode,
                new BigDecimal(bid), new BigDecimal(totalBudget), new BigDecimal(dailyBudget),
                TimeUtils.parse("2026-01-01 00:00:00"), TimeUtils.parse("2027-12-31 23:59:59"), TimeUtils.now(), TimeUtils.now(), TimeUtils.now());
        jdbc.update("INSERT IGNORE INTO ad_review(review_id, ad_id, admin_id, action, reason, reviewed_at) VALUES (?, ?, 'admin_platform', 'APPROVE', '演示广告初始化通过', ?)",
                "review_seed_" + id, id, TimeUtils.now());
    }

    private int count(String sql) {
        Integer value = jdbc.queryForObject(sql, Integer.class);
        return value == null ? 0 : value;
    }
}
