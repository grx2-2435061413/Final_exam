package com.adecosystem.video;

import java.time.LocalDateTime;
import java.util.List;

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
        migrateLegacyTables();
        seedAdmin();
        seedDemoUser();
        cleanupLegacyDemoData();
        seedSlots();
        seedVideos();
    }

    /**
     * The V2 site used a Passport-owned site_user table and had no push_home
     * column. Make an existing local database compatible with V3 on startup.
     */
    private void migrateLegacyTables() {
        if (!columnExists("site_user", "phone") || !columnExists("site_user", "password_hash")
                || !columnExists("site_user", "username") || !columnExists("site_user", "user_id")) {
            jdbc.execute("DROP TABLE IF EXISTS site_user");
            jdbc.execute("CREATE TABLE site_user ("
                    + "user_id VARCHAR(36) PRIMARY KEY,"
                    + "phone VARCHAR(20) NOT NULL,"
                    + "username VARCHAR(50) NOT NULL,"
                    + "nickname VARCHAR(50) NOT NULL,"
                    + "password_hash VARCHAR(100) NOT NULL,"
                    + "failed_attempts INT NOT NULL DEFAULT 0,"
                    + "locked TINYINT NOT NULL DEFAULT 0,"
                    + "last_login_at DATETIME NULL,"
                    + "created_at DATETIME NOT NULL,"
                    + "UNIQUE KEY uk_site_user_phone (phone),"
                    + "UNIQUE KEY uk_site_user_username (username)"
                    + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4");
        }
        if (!columnExists("video", "push_home")) {
            jdbc.execute("ALTER TABLE video ADD COLUMN push_home TINYINT NOT NULL DEFAULT 0");
        }
        if (count("SELECT COUNT(*) FROM ad_slot WHERE slot_id = 'slot_video_related'") == 0
                && count("SELECT COUNT(*) FROM ad_slot WHERE slot_id = 'slot_video_detail_side'") > 0) {
            jdbc.update("UPDATE ad_slot SET slot_id = 'slot_video_related', slot_name = '视频详情相关推荐广告位', position_code = 'video_related', status = 'ENABLED', sync_status = 'PENDING' WHERE slot_id = 'slot_video_detail_side'");
        }
    }

    private void seedAdmin() {
        List<String> hashes = jdbc.queryForList("SELECT password_hash FROM site_admin WHERE login_name = 'videoadmin'", String.class);
        if (hashes.isEmpty()) {
            jdbc.update("INSERT INTO site_admin(admin_id, login_name, password_hash, display_name, status, created_at) VALUES (?, 'videoadmin', ?, '视频管家', 'ACTIVE', ?)",
                    Ids.next("sa"), passwordEncoder.encode("123456"), TimeUtils.now());
        } else {
            String current = hashes.get(0);
            if (current == null || !passwordEncoder.matches("123456", current)) {
                jdbc.update("UPDATE site_admin SET password_hash = ?, display_name = '视频管家', status = 'ACTIVE' WHERE login_name = 'videoadmin'",
                        passwordEncoder.encode("123456"));
            } else {
                jdbc.update("UPDATE site_admin SET display_name = '视频管家', status = 'ACTIVE' WHERE login_name = 'videoadmin'");
            }
        }
    }

    private void seedDemoUser() {
        // V4：手机号统一为 6 位，演示账号改为 138000 / 123456。
        if (count("SELECT COUNT(*) FROM site_user WHERE phone = '138000'") > 0) {
            jdbc.update("UPDATE site_user SET nickname = '138000用户', password_hash = ?, failed_attempts = 0, locked = 0 WHERE phone = '138000'",
                    passwordEncoder.encode("123456"));
            return;
        }
        if (count("SELECT COUNT(*) FROM site_user WHERE phone = '13800000000'") > 0) {
            jdbc.update("UPDATE site_user SET phone = '138000', nickname = '138000用户', password_hash = ?, failed_attempts = 0, locked = 0 WHERE phone = '13800000000'",
                    passwordEncoder.encode("123456"));
            return;
        }
        jdbc.update("INSERT INTO site_user(user_id, phone, username, nickname, password_hash, failed_attempts, locked, last_login_at, created_at) VALUES (?, ?, ?, ?, ?, 0, 0, NULL, ?)",
                Ids.next("u"), "138000", nextUsername(), "138000用户", passwordEncoder.encode("123456"), TimeUtils.now());
    }

    private void cleanupLegacyDemoData() {
        jdbc.update("DELETE FROM video WHERE video_id IN ('v_sports_01', 'v_tech_01', 'v_life_01', 'v_food_01')");
    }

    private void seedSlots() {
        seedSlot("slot_video_home_feed", "视频首页信息流广告位", "video_home_feed");
        seedSlot("slot_video_preroll", "视频播放前贴片广告位", "video_preroll");
        seedSlot("slot_video_related", "视频详情相关推荐广告位", "video_related");
    }

    private void seedSlot(String id, String name, String position) {
        jdbc.update("INSERT IGNORE INTO ad_slot(slot_id, slot_name, position_code, ad_format, width, height, status, sync_status, created_at, updated_at) VALUES (?, ?, ?, 'IMAGE_TEXT', 640, 360, 'ENABLED', 'PENDING', ?, ?)",
                id, name, position, TimeUtils.now(), TimeUtils.now());
    }

    private void seedVideos() {
        LocalDateTime base = TimeUtils.now();
        int[] offset = {0};

        // 科普 (5)
        seedVideo("v_sci_01", "为什么天空是蓝色的？", "用一杯牛奶和手电筒，看懂光的散射。", "SCIENCE", base, offset[0]++ * 7, false);
        seedVideo("v_sci_02", "从月球到火星：人类探测器走过哪些路", "回顾深空探测的重要节点与背后的故事。", "SCIENCE", base, offset[0]++ * 7, false);
        seedVideo("v_sci_03", "显微镜下的雪花是什么样", "六角形结构的形成原理，以及雪花为何各不相同。", "SCIENCE", base, offset[0]++ * 7, false);
        seedVideo("v_sci_04", "声音是怎么被“看见”的", "示波器上的声波实验，让声音拥有形状。", "SCIENCE", base, offset[0]++ * 7, false);
        seedVideo("v_sci_05", "深海一万米", "黑暗、高压和奇特的生物，一起潜入深海。", "SCIENCE", base, offset[0]++ * 7, false);

        // 娱乐 (5)
        seedVideo("v_ent_01", "周末电影夜：五部轻松喜剧推荐", "不烧脑，适合和朋友一起看的轻松片单。", "ENT", base, offset[0]++ * 7, false);
        seedVideo("v_ent_02", "城市街头的即兴音乐", "一场没有排练的路边演出，路过的人停下了脚步。", "ENT", base, offset[0]++ * 7, false);
        seedVideo("v_ent_03", "综艺幕后：一场录制的十二小时", "从灯光到剪辑，看看一档节目如何完成。", "ENT", base, offset[0]++ * 7, false);
        seedVideo("v_ent_04", "旅行短片：在海边等一场日落", "慢下来，记录一天里最温柔的时刻。", "ENT", base, offset[0]++ * 7, false);
        seedVideo("v_ent_05", "猫咪的午睡哲学", "观察一只猫如何把一天过得很慢。", "ENT", base, offset[0]++ * 7, false);

        // 教育 (5)
        seedVideo("v_edu_01", "三分钟看懂勾股定理", "用拼图证明 a²+b²=c²，几何也可以很直观。", "EDU", base, offset[0]++ * 7, false);
        seedVideo("v_edu_02", "英语听力：机场问路场景", "常用句型和跟读练习，开口不再紧张。", "EDU", base, offset[0]++ * 7, false);
        seedVideo("v_edu_03", "如何整理一份清晰的课堂笔记", "康奈尔笔记法和复习节奏，让笔记真正有用。", "EDU", base, offset[0]++ * 7, false);
        seedVideo("v_edu_04", "化学实验：自制酸碱指示剂", "用紫甘蓝观察颜色变化，认识身边的酸碱。", "EDU", base, offset[0]++ * 7, false);
        seedVideo("v_edu_05", "写作课：把一句话写具体", "三个细节，让文字里的画面立起来。", "EDU", base, offset[0]++ * 7, false);

        // 数码 (5)，耳机视频放在最前并推送至首页
        seedVideo("v_dig_01", "无线耳机怎么选：降噪、续航与佩戴", "通勤、运动和办公室，三类需求分别看什么。", "DIGITAL", base, offset[0]++ * 7, true);
        seedVideo("v_dig_02", "手机摄影：夜景模式的三个小技巧", "稳定、曝光和对焦，夜晚也能拍出好照片。", "DIGITAL", base, offset[0]++ * 7, false);
        seedVideo("v_dig_03", "笔记本散热：风扇、硅脂和风道", "高温降频背后的原因，以及日常维护方法。", "DIGITAL", base, offset[0]++ * 7, false);
        seedVideo("v_dig_04", "机械键盘轴体入门", "青轴、红轴、茶轴的手感和使用场景。", "DIGITAL", base, offset[0]++ * 7, false);
        seedVideo("v_dig_05", "智能手表能替代心率带吗", "运动监测数据的差异，以及各自适合的场景。", "DIGITAL", base, offset[0]++ * 7, false);

        // 体育 (4)
        seedVideo("v_spt_01", "晨跑前的五分钟热身", "活动踝、膝、髋的简单动作，让身体进入状态。", "SPORTS", base, offset[0]++ * 7, false);
        seedVideo("v_spt_02", "羽毛球高远球发力要点", "从握拍到转体，把力气用在正确的位置。", "SPORTS", base, offset[0]++ * 7, false);
        seedVideo("v_spt_03", "居家力量训练：无器械三组", "深蹲、俯卧撑和平板支撑，在家也能练。", "SPORTS", base, offset[0]++ * 7, false);
        seedVideo("v_spt_04", "篮球运球基础：体前变向", "降低重心，控制节奏，迈出变向第一步。", "SPORTS", base, offset[0]++ * 7, false);

        // 游戏 (4)
        seedVideo("v_game_01", "新手如何看懂游戏地图", "资源点、路线和视野，地图是一局游戏的说明书。", "GAME", base, offset[0]++ * 7, false);
        seedVideo("v_game_02", "一局比赛的回放分析", "从开局到团战，回看关键决策的来龙去脉。", "GAME", base, offset[0]++ * 7, false);
        seedVideo("v_game_03", "独立游戏推荐：五款小体量佳作", "短小但完整，适合在周末慢慢体验。", "GAME", base, offset[0]++ * 7, false);
        seedVideo("v_game_04", "游戏配音幕后：一句台词的诞生", "情绪、停顿和口型对齐，配音演员如何完成一句台词。", "GAME", base, offset[0]++ * 7, false);
    }

    private void seedVideo(String id, String title, String summary, String category, LocalDateTime base,
                           int minutesAgo, boolean pushHome) {
        LocalDateTime publishedAt = base.minusMinutes(minutesAgo);
        LocalDateTime now = TimeUtils.now();
        jdbc.update("INSERT IGNORE INTO video(video_id, title, summary, video_url, content, cover_url, content_category, status, push_home, published_at, created_at, updated_at) VALUES (?, ?, ?, 'media/sample.mp4', NULL, NULL, ?, 'PUBLISHED', ?, ?, ?, ?)",
                id, title, summary, category, pushHome ? 1 : 0, publishedAt, now, now);
    }

    private String nextUsername() {
        List<String> usernames = jdbc.queryForList("SELECT username FROM site_user", String.class);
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
