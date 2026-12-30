package com.adecosystem.shop;

import java.math.BigDecimal;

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
        if (count("SELECT COUNT(*) FROM site_admin WHERE login_name = 'shopadmin'") == 0) {
            jdbc.update("INSERT INTO site_admin(admin_id, login_name, password_hash, display_name, status, created_at) VALUES (?, ?, ?, ?, 'ACTIVE', ?)",
                    Ids.next("sa"), "shopadmin", passwordEncoder.encode("123456"), "电商管理员", TimeUtils.now());
        }
        seedProduct("p_sports_shoes", "轻量缓震跑鞋", "SPORTS", "299.00", 80, "适合日常慢跑和通勤，轻量回弹，透气网面。");
        seedProduct("p_sports_jacket", "防风运动外套", "SPORTS", "399.00", 50, "春秋户外运动外套，防风防泼水。");
        seedProduct("p_beauty_lipstick", "丝绒雾面口红", "BEAUTY", "129.00", 120, "轻薄显色，日常通勤妆容。");
        seedProduct("p_beauty_cream", "修护保湿面霜", "BEAUTY", "189.00", 80, "保湿修护，适合干性与混合性肌肤。");
        seedProduct("p_digital_headphone", "无线降噪耳机", "DIGITAL", "499.00", 60, "主动降噪，长续航，通勤与学习都适合。");
        seedProduct("p_digital_watch", "智能运动手表", "DIGITAL", "799.00", 40, "心率、睡眠、运动记录，多场景续航。");
        seedProduct("p_fashion_bag", "通勤托特包", "FASHION", "259.00", 60, "大容量通勤包，简洁耐看。");
        seedProduct("p_home_lamp", "护眼台灯", "HOME", "159.00", 70, "无频闪光源，桌面阅读和办公。");
        seedProduct("p_food_coffee", "精品挂耳咖啡", "FOOD", "59.00", 200, "多产地拼配，办公室随时手冲。");
        seedProduct("p_books_design", "设计中的设计", "BOOKS", "68.00", 100, "设计思维与日常观察的经典读本。");
    }

    private void seedProduct(String id, String name, String category, String price, int stock, String description) {
        jdbc.update("INSERT IGNORE INTO product(product_id, name, category_code, price, stock, description, image_url, status, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, NULL, 'ON_SALE', ?, ?)",
                id, name, category, new BigDecimal(price), stock, description, TimeUtils.now(), TimeUtils.now());
    }

    private int count(String sql) {
        Integer value = jdbc.queryForObject(sql, Integer.class);
        return value == null ? 0 : value;
    }
}
