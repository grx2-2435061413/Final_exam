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
    private final String newsBaseUrl;
    private final String videoBaseUrl;

    public AdHubInitializer(JdbcTemplate jdbc, PasswordEncoder passwordEncoder,
                            @Value("${app.adhub.base-url}") String adBaseUrl,
                            @Value("${app.shop.base-url}") String shopBaseUrl,
                            @Value("${app.news.base-url}") String newsBaseUrl,
                            @Value("${app.video.base-url}") String videoBaseUrl) {
        this.jdbc = jdbc;
        this.passwordEncoder = passwordEncoder;
        this.adBaseUrl = adBaseUrl;
        this.shopBaseUrl = shopBaseUrl;
        this.newsBaseUrl = newsBaseUrl;
        this.videoBaseUrl = videoBaseUrl;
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
        seedMember("member_news", "MEDIA", "今日资讯", newsBaseUrl, "news-app", "news-secret", "news_pub", "PUBLISHER", "今日资讯广告位提供者");
        seedMember("member_video", "MEDIA", "微风视频", videoBaseUrl, "video-app", "video-secret", "video_pub", "PUBLISHER", "微风视频广告位提供者");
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
                {"DIGITAL", "数码", "1"}, {"FASHION", "服装", "2"}, {"HOME", "家居", "3"},
                {"FOOD", "食品", "4"}, {"BOOKS", "图书", "5"}, {"SPORTS", "体育", "6"}
        };
        for (String[] c : categories) {
            jdbc.update("INSERT INTO category(category_code, category_name, sort_no, enabled) VALUES (?, ?, ?, 1) ON DUPLICATE KEY UPDATE category_name = VALUES(category_name), sort_no = VALUES(sort_no), enabled = 1",
                    c[0], c[1], Integer.parseInt(c[2]));
        }
    }

    private void seedConfigs() {
        jdbc.update("INSERT IGNORE INTO platform_config(config_key, config_value, description, updated_at) VALUES ('commission_rate', '0.10', '平台服务费率', ?)", TimeUtils.now());
        jdbc.update("INSERT IGNORE INTO platform_config(config_key, config_value, description, updated_at) VALUES ('click_valid_minutes', '30', '点击有效时间窗口（分钟）', ?)", TimeUtils.now());
    }

    private void seedDemoAds() {
        seedAd("ad_headphone_digital", "耳机新品推广", "无线降噪耳机", "主动降噪，长续航，通勤与学习都合适。",
                "DIGITAL", "CPC", "1.200000", "2000.00", "300.00",
                shopBaseUrl + "/product.html?id=p_digital_headphone", "ad-digital.svg");
        seedAd("ad_watch_digital", "智能手表推广", "智能运动手表", "心率、睡眠与运动记录，一表掌握。",
                "DIGITAL", "CPM", "18.000000", "1500.00", "250.00",
                shopBaseUrl + "/product.html?id=p_digital_watch", "ad-digital.svg");
        seedAd("ad_headphone_cpm", "耳机优惠推广", "无线耳机限时优惠", "轻巧佩戴，清晰通话，适合日常使用。",
                "DIGITAL", "CPM", "20.000000", "1500.00", "250.00",
                shopBaseUrl + "/product.html?id=p_digital_headphone", "ad-digital.svg");
        seedAd("ad_sports_shoes", "运动跑鞋推广", "轻量缓震跑鞋", "适合日常慢跑和通勤，轻量回弹，透气网面。",
                "SPORTS", "CPC", "1.000000", "1000.00", "200.00",
                shopBaseUrl + "/product.html?id=p_sports_shoes", "ad-sports.svg");
        seedAd("ad_sports_jacket", "运动外套推广", "防风运动外套", "春秋户外运动外套，防风防泼水。",
                "SPORTS", "CPM", "15.000000", "1200.00", "200.00",
                shopBaseUrl + "/product.html?id=p_sports_jacket", "ad-sports.svg");
        seedAd("ad_sports_shoes_cpm", "跑鞋品牌推广", "轻量缓震跑鞋", "轻量回弹，长距离慢跑也舒适。",
                "SPORTS", "CPM", "14.000000", "1200.00", "200.00",
                shopBaseUrl + "/product.html?id=p_sports_shoes", "ad-sports.svg");
        seedAd("ad_home_lamp", "护眼台灯推广", "护眼台灯", "无频闪光源，桌面阅读和办公更舒适。",
                "HOME", "CPC", "0.800000", "1000.00", "200.00",
                shopBaseUrl + "/product.html?id=p_home_lamp", "ad-home.svg");
        seedAd("ad_food_coffee", "挂耳咖啡推广", "精品挂耳咖啡", "多产地拼配，办公室随时手冲。",
                "FOOD", "CPM", "12.000000", "1000.00", "200.00",
                shopBaseUrl + "/product.html?id=p_food_coffee", "ad-food.svg");
        seedAd("ad_fashion_bag", "通勤包推广", "通勤托特包", "大容量，简洁耐看，日常通勤好搭配。",
                "FASHION", "CPC", "0.900000", "1000.00", "200.00",
                shopBaseUrl + "/product.html?id=p_fashion_bag", "ad-fashion.svg");
        seedAd("ad_books_design", "设计图书推广", "设计中的设计", "设计思维与日常观察的经典读本。",
                "BOOKS", "CPM", "10.000000", "1000.00", "200.00",
                shopBaseUrl + "/product.html?id=p_books_design", "ad-books.svg");
    }

    private void seedAd(String id, String adName, String title, String description, String category, String mode,
                        String bid, String totalBudget, String dailyBudget, String landingUrl, String imageName) {
        if (count("SELECT COUNT(*) FROM ad_campaign WHERE ad_id = '" + id + "'") > 0) {
            return;
        }
        jdbc.update("INSERT IGNORE INTO ad_campaign(ad_id, member_id, created_by_account_id, ad_name, title, description, image_url, landing_url, target_category_code, billing_mode, bid, budget_total, budget_daily, start_time, end_time, audit_status, reject_reason, paused, reviewed_by, reviewed_at, created_at, updated_at) VALUES (?, 'member_shop', 'account_advertiser', ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'APPROVED', NULL, 0, 'admin_platform', ?, ?, ?)",
                id, adName, title, description, adBaseUrl + "/assets/" + imageName, landingUrl, category, mode,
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
