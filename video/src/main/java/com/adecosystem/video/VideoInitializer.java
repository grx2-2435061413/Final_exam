package com.adecosystem.video;

import org.springframework.boot.CommandLineRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import com.adecosystem.common.Ids;
import com.adecosystem.common.TimeUtils;

@Component
public class VideoInitializer implements CommandLineRunner {

    private final JdbcTemplate jdbc;
    private final PasswordEncoder passwordEncoder;

    public VideoInitializer(JdbcTemplate jdbc, PasswordEncoder passwordEncoder) {
        this.jdbc = jdbc;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public void run(String... args) {
        if (count("SELECT COUNT(*) FROM site_admin WHERE login_name = 'videoadmin'") == 0) {
            jdbc.update("INSERT INTO site_admin(admin_id, login_name, password_hash, display_name, status, created_at) VALUES (?, 'videoadmin', ?, '视频媒体管理员', 'ACTIVE', ?)",
                    Ids.next("sa"), passwordEncoder.encode("123456"), TimeUtils.now());
        }
        seedVideo("v_sports_01", "城市慢跑：一双跑鞋的日常", "从通勤到周末慢跑，运动正在变成一种轻松的生活方式。", "运动");
        seedVideo("v_tech_01", "无线耳机的日常体验", "降噪、续航和佩戴感，是通勤路上最常被提到的三个词。", "科技");
        seedVideo("v_life_01", "周末短途旅行片段", "把行程留一点空白，换一种节奏。", "生活");
        seedVideo("v_food_01", "办公室里的挂耳咖啡", "简单、稳定，几分钟就能得到一杯咖啡。", "美食");
        seedSlot("slot_video_home_feed", "视频首页信息流卡片", "video_home_feed");
        seedSlot("slot_video_detail_side", "视频播放页右侧卡片", "video_detail_side");
    }

    private void seedVideo(String id, String title, String summary, String category) {
        jdbc.update("INSERT IGNORE INTO video(video_id, title, summary, video_url, content, cover_url, content_category, status, published_at, created_at, updated_at) VALUES (?, ?, ?, ?, ?, NULL, ?, 'PUBLISHED', ?, ?, ?)",
                id, title, summary, "media/sample.mp4", summary, category, TimeUtils.now(), TimeUtils.now(), TimeUtils.now());
    }

    private void seedSlot(String id, String name, String position) {
        jdbc.update("INSERT IGNORE INTO ad_slot(slot_id, slot_name, position_code, ad_format, width, height, status, sync_status, created_at, updated_at) VALUES (?, ?, ?, 'IMAGE_TEXT', 640, 360, 'ENABLED', 'PENDING', ?, ?)",
                id, name, position, TimeUtils.now(), TimeUtils.now());
    }

    private int count(String sql) {
        Integer value = jdbc.queryForObject(sql, Integer.class);
        return value == null ? 0 : value;
    }
}
