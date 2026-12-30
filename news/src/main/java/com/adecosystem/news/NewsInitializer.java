package com.adecosystem.news;

import org.springframework.boot.CommandLineRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import com.adecosystem.common.Ids;
import com.adecosystem.common.TimeUtils;

@Component
public class NewsInitializer implements CommandLineRunner {

    private final JdbcTemplate jdbc;
    private final PasswordEncoder passwordEncoder;

    public NewsInitializer(JdbcTemplate jdbc, PasswordEncoder passwordEncoder) {
        this.jdbc = jdbc;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public void run(String... args) {
        if (count("SELECT COUNT(*) FROM site_admin WHERE login_name = 'newsadmin'") == 0) {
            jdbc.update("INSERT INTO site_admin(admin_id, login_name, password_hash, display_name, status, created_at) VALUES (?, 'newsadmin', ?, '新闻媒体管理员', 'ACTIVE', ?)",
                    Ids.next("sa"), passwordEncoder.encode("123456"), TimeUtils.now());
        }
        seedArticle("a_sports_01", "城市慢跑热潮：一双跑鞋背后的消费新趋势", "从通勤到周末慢跑，运动户外消费正在走进更多人的日常。", "运动", "最近，城市里的慢跑路线慢慢多了起来。比起追求成绩，更多人把跑步当作放松和整理思绪的方式。\n\n跑鞋的选择也随之变化：轻量、缓震、透气和日常百搭，成为消费者更在意的关键词。运动不再只属于赛场，也成为一种生活方式。\n\n对于品牌来说，如何把专业性能翻译成日常语言，是新的课题。");
        seedArticle("a_life_01", "年轻人开始为“情绪价值”买单", "一件小物、一杯咖啡、一段独处时间，都能成为生活的缓冲。", "生活", "消费的理由正在变得多元。除了实用，人们也越来越重视一件商品带来的情绪价值。\n\n这种变化并不意味着冲动消费，而是消费者更愿意为自己的兴趣和感受做选择。\n\n对商家而言，理解用户真正关注什么，比单纯堆砌卖点更重要。");
        seedArticle("a_tech_01", "数码新品观察：耳机与手表继续升级", "降噪、续航和健康监测，仍是可穿戴设备的核心竞争点。", "科技", "过去一年，无线耳机和智能手表依然是数码消费的热门品类。\n\n用户关注的重点正在从参数转向体验：佩戴是否舒适、连接是否稳定、数据是否有用。\n\n当产品功能逐渐趋同，品牌需要更清楚地回答“它能为我的日常解决什么问题”。");
        seedArticle("a_travel_01", "周末短途旅行，如何轻装上阵", "一个背包、一双好鞋和一份不过度规划的行程。", "旅行", "周末很短，但足够离开熟悉的街区，换一种节奏。\n\n轻装出行的关键不是带得少，而是带得对。舒适的鞋子、方便的收纳和一件防风外套，往往比更多行李更有用。\n\n把行程留一点空白，也许会遇到计划之外的风景。");
        seedArticle("a_books_01", "阅读正在回到日常", "在碎片化信息之外，越来越多人重新拿起纸质书。", "阅读", "当信息越来越快，阅读反而成了一种主动的慢下来。\n\n许多人发现，一本书带来的不只是知识，还有一段完整的注意力。\n\n从通勤路上的一小章，到睡前的十几页，阅读正在以更轻的方式回到日常。");
        seedArticle("a_food_01", "一杯挂耳咖啡的日常", "简单、稳定、不需要复杂设备，是它受欢迎的原因。", "美食", "对于办公室和旅行场景来说，挂耳咖啡提供了一种不将就的方便。\n\n撕开、注水、等待，几分钟就能得到一杯风味稳定的咖啡。\n\n它未必取代手冲，但让更多人在忙碌中保留了一点自己的节奏。");
        seedSlot("slot_news_home_top", "新闻首页顶部横幅", "news_home_top");
        seedSlot("slot_news_article_bottom", "新闻正文底部横幅", "news_article_bottom");
    }

    private void seedArticle(String id, String title, String summary, String category, String content) {
        jdbc.update("INSERT IGNORE INTO article(article_id, title, summary, content, cover_url, content_category, status, published_at, created_at, updated_at) VALUES (?, ?, ?, ?, NULL, ?, 'PUBLISHED', ?, ?, ?)",
                id, title, summary, content, category, TimeUtils.now(), TimeUtils.now(), TimeUtils.now());
    }

    private void seedSlot(String id, String name, String position) {
        jdbc.update("INSERT IGNORE INTO ad_slot(slot_id, slot_name, position_code, ad_format, width, height, status, sync_status, created_at, updated_at) VALUES (?, ?, ?, 'IMAGE_TEXT', 640, 200, 'ENABLED', 'PENDING', ?, ?)",
                id, name, position, TimeUtils.now(), TimeUtils.now());
    }

    private int count(String sql) {
        Integer value = jdbc.queryForObject(sql, Integer.class);
        return value == null ? 0 : value;
    }
}
