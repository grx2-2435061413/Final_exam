package com.adecosystem.shop;

import java.math.BigDecimal;
import java.util.List;

import org.springframework.boot.CommandLineRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import com.adecosystem.common.Ids;
import com.adecosystem.common.TimeUtils;

@Component
public class ShopInitializer implements CommandLineRunner {

    private final JdbcTemplate jdbc;
    private final PasswordEncoder passwordEncoder;

    public ShopInitializer(JdbcTemplate jdbc, PasswordEncoder passwordEncoder) {
        this.jdbc = jdbc;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public void run(String... args) {
        migrateLocalSchema();
        seedAdmin();
        seedDemoUser();
        seedProducts();
    }

    private void migrateLocalSchema() {
        // The previous version stored shared-account references in site_user(uid, nickname, ...).
        // V3 keeps local accounts, so the legacy table is replaced once with the phone-based local account table.
        if (!columnExists("site_user", "phone")) {
            jdbc.execute("DROP TABLE IF EXISTS site_user");
            jdbc.execute("CREATE TABLE site_user ("
                    + "user_id VARCHAR(36) PRIMARY KEY, "
                    + "phone VARCHAR(20) NOT NULL UNIQUE, "
                    + "username VARCHAR(50) NOT NULL UNIQUE, "
                    + "nickname VARCHAR(50) NOT NULL, "
                    + "password_hash VARCHAR(100) NOT NULL, "
                    + "failed_attempts INT NOT NULL DEFAULT 0, "
                    + "locked INT NOT NULL DEFAULT 0, "
                    + "last_login_at DATETIME NULL, "
                    + "created_at DATETIME NOT NULL, "
                    + "INDEX idx_site_user_phone (phone)"
                    + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4");
        }
        // LocalAuthService parses the locked flag as a number, so keep it INT rather than
        // MySQL's TINYINT(1), which the JDBC driver maps to Boolean.
        jdbc.execute("ALTER TABLE site_user MODIFY COLUMN locked INT NOT NULL DEFAULT 0");
        if (!columnExists("orders", "shipped_at")) {
            jdbc.execute("ALTER TABLE orders ADD COLUMN shipped_at DATETIME NULL AFTER created_at");
        }
        if (!columnExists("behavior_event", "reported_at")) {
            jdbc.execute("ALTER TABLE behavior_event ADD COLUMN reported_at DATETIME NULL");
        }
    }

    private void seedAdmin() {
        if (count("SELECT COUNT(*) FROM site_admin WHERE login_name = 'shopadmin'") == 0) {
            jdbc.update("INSERT INTO site_admin(admin_id, login_name, password_hash, display_name, status, created_at) VALUES (?, ?, ?, ?, 'ACTIVE', ?)",
                    Ids.next("sa"), "shopadmin", passwordEncoder.encode("123456"), "商家", TimeUtils.now());
        } else {
            jdbc.update("UPDATE site_admin SET display_name = '商家' WHERE login_name = 'shopadmin'");
        }
    }

    private void seedDemoUser() {
        boolean hasNewPhone = count("SELECT COUNT(*) FROM site_user WHERE phone = '138000'") > 0;
        if (!hasNewPhone && count("SELECT COUNT(*) FROM site_user WHERE phone = '13800000000'") > 0) {
            // V4 将演示手机号从 11 位迁移为 6 位；连同历史订单、购物车和行为数据一并迁移，避免演示数据丢失。
            jdbc.update("UPDATE site_user SET phone = '138000', nickname = '138000用户' WHERE phone = '13800000000'");
            jdbc.update("UPDATE orders SET uid = '138000' WHERE uid = '13800000000'");
            jdbc.update("UPDATE cart_item SET uid = '138000' WHERE uid = '13800000000'");
            jdbc.update("UPDATE behavior_event SET uid = '138000' WHERE uid = '13800000000'");
            jdbc.update("UPDATE receiver_address SET uid = '138000' WHERE uid = '13800000000'");
            hasNewPhone = true;
        }
        if (!hasNewPhone) {
            jdbc.update("INSERT INTO site_user(user_id, phone, username, nickname, password_hash, failed_attempts, locked, last_login_at, created_at) VALUES (?, ?, ?, ?, ?, 0, 0, NULL, ?)",
                    "u_demo_shop", "138000", demoUsername(), "138000用户", passwordEncoder.encode("123456"), TimeUtils.now());
        } else {
            jdbc.update("UPDATE site_user SET nickname = '138000用户' WHERE phone = '138000'");
        }
    }

    private String demoUsername() {
        List<String> usernames = jdbc.queryForList("SELECT username FROM site_user", String.class);
        if (!usernames.contains("user1")) {
            return "user1";
        }
        int max = 0;
        for (String value : usernames) {
            if (value != null && value.matches("user\\d+")) {
                try {
                    max = Math.max(max, Integer.parseInt(value.substring(4)));
                } catch (Exception ignored) {
                    // Ignore malformed historical usernames.
                }
            }
        }
        return "user" + (max + 1);
    }

    private void seedProducts() {
        // Remove two legacy V2 demo products whose category no longer exists in the six V3 categories.
        jdbc.update("DELETE FROM product WHERE product_id IN ('p_beauty_lipstick', 'p_beauty_cream')");

        seedProduct("p_digital_headphone", "无线降噪耳机", "DIGITAL", "499.00", 60, "主动降噪，40 小时长续航，通勤、学习和出差都能安静下来。");
        seedProduct("p_digital_watch", "智能运动手表", "DIGITAL", "799.00", 40, "心率、睡眠与多种运动模式记录，一周续航，抬腕即见。");
        seedProduct("p_digital_keyboard", "机械键盘", "DIGITAL", "349.00", 55, "紧凑布局，热插拔轴体，敲击手感清脆，办公游戏都顺手。");
        seedProduct("p_digital_powerbank", "便携充电宝", "DIGITAL", "129.00", 120, "轻巧机身，支持双设备同时充电，出门随身带。");
        seedProduct("p_digital_camera", "复古数码相机", "DIGITAL", "1299.00", 25, "复古外观与胶片滤镜，记录旅行和日常的小确幸。");

        seedProduct("p_fashion_bag", "通勤托特包", "FASHION", "259.00", 60, "大容量通勤包，简洁耐看，可放电脑与文件。");
        seedProduct("p_fashion_jacket", "简约风衣外套", "FASHION", "459.00", 45, "利落剪裁，春秋通勤百搭，面料防风挺括。");
        seedProduct("p_fashion_sneakers", "百搭休闲板鞋", "FASHION", "329.00", 70, "简约鞋型，柔软鞋底，日常出行轻松搭配。");
        seedProduct("p_fashion_scarf", "羊毛混纺围巾", "FASHION", "129.00", 90, "柔软亲肤，纯色百搭，秋冬保暖必备。");
        seedProduct("p_fashion_glasses", "轻质防蓝光眼镜", "FASHION", "199.00", 65, "轻量镜架，减少屏幕蓝光刺激，佩戴不压鼻。");

        seedProduct("p_home_lamp", "护眼台灯", "HOME", "159.00", 70, "无频闪光源，亮度和色温可调，桌面阅读更舒适。");
        seedProduct("p_home_pillow", "记忆棉枕", "HOME", "129.00", 100, "人体工学曲线，慢回弹记忆棉，贴合颈部。");
        seedProduct("p_home_kettle", "恒温电热水壶", "HOME", "189.00", 60, "多档恒温，快速烧水，泡茶冲奶都方便。");
        seedProduct("p_home_storage", "棉麻收纳箱", "HOME", "79.00", 150, "可折叠设计，棉麻面料，衣物杂物分区整理。");
        seedProduct("p_home_diffuser", "无火香薰礼盒", "HOME", "99.00", 110, "自然植物香调，持久散香，为房间添一份放松。");

        seedProduct("p_food_coffee", "精品挂耳咖啡", "FOOD", "59.00", 200, "多产地拼配，办公室也能随时手冲一杯。");
        seedProduct("p_food_nuts", "每日坚果礼盒", "FOOD", "89.00", 180, "多种坚果与果干科学配比，独立小包装。");
        seedProduct("p_food_tea", "高山云雾绿茶", "FOOD", "69.00", 140, "清明前采摘，清香回甘，冷泡热泡皆宜。");
        seedProduct("p_food_chocolate", "黑巧克力礼盒", "FOOD", "79.00", 160, "可可含量 70%，微苦回甘，节日送礼体面。");
        seedProduct("p_food_honey", "天然百花蜂蜜", "FOOD", "49.00", 220, "自然成熟蜜，口感清甜，冲水或搭配早餐。");

        seedProduct("p_books_design", "设计中的设计", "BOOKS", "68.00", 100, "设计思维与日常观察的经典读本。");
        seedProduct("p_books_history", "人类简史", "BOOKS", "78.00", 90, "从认知革命到现代社会，重新理解人类的历程。");
        seedProduct("p_books_programming", "代码整洁之道", "BOOKS", "89.00", 75, "写给开发者的习惯养成书，让代码更易读易维护。");
        seedProduct("p_books_psychology", "被讨厌的勇气", "BOOKS", "59.00", 130, "以对话形式讲述阿德勒心理学，学会课题分离。");
        seedProduct("p_books_novel", "百年孤独", "BOOKS", "55.00", 95, "魔幻现实主义经典，布恩迪亚家族七代人的传奇。");

        seedProduct("p_sports_shoes", "轻量缓震跑鞋", "SPORTS", "299.00", 80, "适合日常慢跑和通勤，轻量回弹，透气网面。");
        seedProduct("p_sports_jacket", "防风运动外套", "SPORTS", "399.00", 50, "春秋户外运动外套，防风防泼水。");
        seedProduct("p_sports_dumbbell", "可调节哑铃", "SPORTS", "199.00", 45, "多档重量调节，家用力量训练省空间。");
        seedProduct("p_sports_yogamat", "防滑瑜伽垫", "SPORTS", "89.00", 120, "加厚防滑，回弹支撑，居家拉伸和瑜伽都适合。");
        seedProduct("p_sports_bottle", "运动保温水壶", "SPORTS", "109.00", 140, "大容量保温保冷，运动出行随时补水。");
    }

    private void seedProduct(String id, String name, String category, String price, int stock, String description) {
        jdbc.update("INSERT IGNORE INTO product(product_id, name, category_code, price, stock, description, image_url, status, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, NULL, 'ON_SALE', ?, ?)",
                id, name, category, new BigDecimal(price), stock, description, TimeUtils.now(), TimeUtils.now());
    }

    private boolean columnExists(String table, String column) {
        Integer value = jdbc.queryForObject("SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = ? AND COLUMN_NAME = ?",
                Integer.class, table, column);
        return value != null && value > 0;
    }

    private int count(String sql) {
        Integer value = jdbc.queryForObject(sql, Integer.class);
        return value == null ? 0 : value;
    }
}
