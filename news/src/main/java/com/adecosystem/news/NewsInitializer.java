package com.adecosystem.news;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import com.adecosystem.common.Ids;
import com.adecosystem.common.TimeUtils;

@Component
public class NewsInitializer implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(NewsInitializer.class);

    private static final String[] OBSOLETE_ARTICLE_IDS = {
            "a_sports_01", "a_life_01", "a_tech_01", "a_travel_01", "a_books_01", "a_food_01"
    };

    private static final String CREATE_SITE_USER = """
            CREATE TABLE IF NOT EXISTS site_user (
                user_id VARCHAR(36) PRIMARY KEY,
                phone VARCHAR(20) NOT NULL UNIQUE,
                username VARCHAR(50) NOT NULL UNIQUE,
                nickname VARCHAR(50) NOT NULL,
                password_hash VARCHAR(100) NOT NULL,
                failed_attempts INT NOT NULL DEFAULT 0,
                locked TINYINT NOT NULL DEFAULT 0,
                last_login_at DATETIME NULL,
                created_at DATETIME NOT NULL
            ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
            """;

    private static final String CREATE_COMMENT = """
            CREATE TABLE IF NOT EXISTS article_comment (
                comment_id VARCHAR(36) PRIMARY KEY,
                article_id VARCHAR(50) NOT NULL,
                uid VARCHAR(20) NOT NULL,
                nickname VARCHAR(50) NOT NULL,
                content VARCHAR(1000) NOT NULL,
                created_at DATETIME NOT NULL,
                INDEX idx_comment_article (article_id),
                INDEX idx_comment_uid (uid)
            ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
            """;

    private static final String CREATE_FAVORITE = """
            CREATE TABLE IF NOT EXISTS article_favorite (
                article_id VARCHAR(50) NOT NULL,
                uid VARCHAR(20) NOT NULL,
                created_at DATETIME NOT NULL,
                PRIMARY KEY (article_id, uid),
                INDEX idx_favorite_uid (uid)
            ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
            """;

    private final JdbcTemplate jdbc;
    private final PasswordEncoder passwordEncoder;

    public NewsInitializer(JdbcTemplate jdbc, PasswordEncoder passwordEncoder) {
        this.jdbc = jdbc;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public void run(String... args) {
        migrateSchema();
        removeObsoleteSeedArticles();
        normalizeLegacyCategories();
        seedAdmin();
        seedDemoUser();
        seedArticles();
        seedComments();
        seedSlots();
    }

    /**
     * 兼容从 V2 升级：旧 site_user 是 Passport SSO 用户表，直接切换为 V3 本地账号表；
     * 旧的 article 表缺少 push_home 时补上该字段。
     */
    private void migrateSchema() {
        if (tableExists("site_user")
                && (!columnExists("site_user", "phone") || !columnExists("site_user", "password_hash"))) {
            log.info("检测到旧版 site_user 表，切换为 V3 本地账号表");
            jdbc.execute("DROP TABLE site_user");
        }
        jdbc.execute(CREATE_SITE_USER);
        if (tableExists("article") && !columnExists("article", "push_home")) {
            log.info("为 article 表补充 push_home 字段");
            jdbc.execute("ALTER TABLE article ADD COLUMN push_home TINYINT NOT NULL DEFAULT 0");
        }
        jdbc.execute(CREATE_COMMENT);
        jdbc.execute(CREATE_FAVORITE);
    }

    private void removeObsoleteSeedArticles() {
        for (String id : OBSOLETE_ARTICLE_IDS) {
            jdbc.update("DELETE FROM article_comment WHERE article_id = ?", id);
            jdbc.update("DELETE FROM article_favorite WHERE article_id = ?", id);
            jdbc.update("DELETE FROM article WHERE article_id = ?", id);
        }
    }

    private void normalizeLegacyCategories() {
        Map<String, String> legacy = new LinkedHashMap<>();
        legacy.put("科技", "TECH");
        legacy.put("教育", "EDU");
        legacy.put("财经", "FINANCE");
        legacy.put("国际", "INTL");
        legacy.put("体育", "SPORTS");
        legacy.put("娱乐", "ENT");
        legacy.put("运动", "SPORTS");
        legacy.put("生活", "ENT");
        legacy.put("旅行", "INTL");
        legacy.put("阅读", "EDU");
        legacy.put("美食", "ENT");
        for (Map.Entry<String, String> entry : legacy.entrySet()) {
            jdbc.update("UPDATE article SET content_category = ? WHERE content_category = ?",
                    entry.getValue(), entry.getKey());
        }
    }

    private void seedAdmin() {
        if (count("SELECT COUNT(*) FROM site_admin WHERE login_name = 'newsadmin'") == 0) {
            jdbc.update("INSERT INTO site_admin(admin_id, login_name, password_hash, display_name, status, created_at) "
                            + "VALUES (?, 'newsadmin', ?, '新闻管家', 'ACTIVE', ?)",
                    Ids.next("sa"), passwordEncoder.encode("123456"), TimeUtils.now());
        } else {
            jdbc.update("UPDATE site_admin SET display_name = '新闻管家' WHERE login_name = 'newsadmin' AND display_name <> '新闻管家'");
        }
    }

    private void seedDemoUser() {
        if (count("SELECT COUNT(*) FROM site_user WHERE phone = '13800000000'") == 0) {
            jdbc.update("INSERT IGNORE INTO site_user(user_id, phone, username, nickname, password_hash, failed_attempts, locked, last_login_at, created_at) "
                            + "VALUES (?, '13800000000', 'user1', '资讯读者', ?, 0, 0, NULL, ?)",
                    Ids.next("u"), passwordEncoder.encode("123456"), TimeUtils.now());
        }
    }

    private void seedArticles() {
        List<SeedArticle> articles = new ArrayList<>();
        articles.add(new SeedArticle("news_seed_01", "耳机科技新观察：降噪、续航与空间音频的下一站",
                "从通勤降噪到空间音频，耳机正在成为随身音频与智能交互的入口。", "TECH", true,
                "过去一年，无线耳机市场最明显的变化，是消费者不再只盯着价格，而是更在意佩戴、降噪和续航之间的平衡。通勤路上能不能隔开噪声，一次充电能不能撑过一天，成为很多人换机时最先问的问题。\n\n空间音频和智能交互也在成为新的卖点。耳机不再只是听歌工具，它开始承担语音助手、实时翻译和运动监测等角色。体验是否自然、连接是否稳定，比单纯堆叠参数更重要。\n\n对品牌来说，真正的挑战是把技术翻译成日常体验：戴得久、听得清、用得顺手，才是用户愿意长期留在耳朵上的理由。"));
        articles.add(new SeedArticle("news_seed_02", "职业教育的新机会：技能提升成为职场刚需",
                "当岗位变化越来越快，职业教育正在从补课变成持续的自我更新。", "EDU", true,
                "岗位的变化越来越快，过去学一次用很久的知识，正在被持续更新的技能取代。职业教育因此不再只是毕业前的补课，而成为职场中的长期投资。\n\n从数字技能、数据分析到表达和协作，学习者更关注课程能否解决实际问题。培训机构和学校也在调整方式，增加项目实践和真实案例。\n\n对个人来说，与其焦虑地追逐热点，不如选定方向，把学习安排进日常。持续的小步积累，往往比短期冲刺更有力量。"));
        articles.add(new SeedArticle("news_seed_03", "消费金融新趋势：理性借贷与信用管理并重",
                "从追求规模到重视质量，消费金融正在回到服务真实需求的轨道。", "FINANCE", true,
                "消费金融正在从追求规模转向更重视质量。机构在授信时更关注用户的真实需求、还款能力和长期信用记录。\n\n对用户而言，理性借贷的前提是清楚自己的现金流。量入为出、按时还款、量力而行，才能让金融工具服务生活，而不是增加负担。\n\n行业的发展也离不开透明和规范。清晰展示费用和还款计划，帮助用户理解选择背后的成本，是市场走向成熟的标志。"));
        articles.add(new SeedArticle("news_seed_04", "国际航运市场回暖，跨境物流迎来新变化",
                "港口更繁忙，航线更灵活，跨境商家需要重新安排交付节奏。", "INTL", true,
                "随着全球贸易活动的恢复，国际航运市场出现回暖迹象。港口作业更加繁忙，运力和航线的调整也更加灵活。\n\n跨境物流的变化，直接影响到企业的交付周期和库存安排。对中小商家来说，提前了解船期、清关和末端配送环节，有助于减少不确定性。\n\n航运市场的波动仍在，数字化和多元化运输方式正在成为降低风险的手段。稳定、可预期的物流，是跨境生意的重要基础。"));
        articles.add(new SeedArticle("news_seed_05", "城市慢跑热潮：一双跑鞋背后的消费新趋势",
                "从通勤到周末慢跑，运动户外消费正在走进更多人的日常。", "SPORTS", true,
                "城市里的慢跑路线慢慢多了起来。比起追求成绩，更多人把跑步当作放松和整理思绪的方式。\n\n跑鞋的选择也随之变化：轻量、缓震、透气和日常百搭，成为消费者更在意的关键词。运动不再只属于赛场，也成为一种生活方式。\n\n对于品牌来说，如何把专业性能翻译成日常语言，是新的课题。一双适合日常的跑鞋，可能比更多参数更能打动消费者。"));
        articles.add(new SeedArticle("news_seed_06", "电影市场回暖，现实题材作品受到关注",
                "观众回到影院，也把目光投向了更贴近生活的故事。", "ENT", true,
                "电影市场正在恢复活力，现实题材作品受到越来越多关注。观众希望在大银幕上看到贴近生活的故事和真实的人物。\n\n从创作角度看，好故事依然是最稀缺的资源。剧本打磨、表演质感和细节呈现，比宣传声量更能决定口碑。\n\n影院也在寻找新的体验方式。合理的排片、舒适的观影环境和有诚意的内容，正在重新把观众请回座位。"));
        articles.add(new SeedArticle("news_seed_07", "芯片产业观察：先进制程与封装技术迎来新进展",
                "性能、功耗与成本的平衡，仍是芯片产业共同面对的课题。", "TECH", true,
                "芯片产业是技术密集、投入周期长的领域。先进制程的推进和先进封装的发展，为性能提升提供了新的空间。\n\n在算力需求不断增长的背景下，如何平衡性能、功耗和成本，成为设计者和制造商共同面对的问题。产业链上下游的协同也更加重要。\n\n技术突破需要时间，也需要稳定的投入。对行业来说，耐心、人才和开放合作，和单点突破同样关键。"));
        articles.add(new SeedArticle("news_seed_08", "在线教育回归理性，内容质量成竞争关键",
                "低价和流量之外，课程本身是否扎实正在成为用户的选择标准。", "EDU", true,
                "经历快速发展之后，在线教育正在回归理性。用户不再只被低价和流量吸引，而是更看重课程内容和学习效果。\n\n一门课程是否有清晰的结构、耐心的讲解和及时的反馈，决定了学员愿不愿意坚持。优质内容正在成为平台最核心的竞争力。\n\n技术可以改善体验，但不能替代教学本身。把课程做扎实，尊重学习规律，才能让在线学习真正发挥价值。"));
        articles.add(new SeedArticle("news_seed_09", "绿色金融加速落地，更多资金流向低碳产业",
                "节能环保、清洁能源和绿色交通，正在获得更多金融支持。", "FINANCE", true,
                "绿色金融正在把更多资金引向低碳产业。节能环保、清洁能源和绿色交通等领域，获得了多样化的融资支持。\n\n金融机构在评估项目时，越来越重视环境效益与长期回报。信息披露和风险管理的完善，让资金能够更准确地流向真正需要的地方。\n\n对企业和个人而言，绿色选择不只是责任，也是一种面向未来的投资。低碳转型需要金融、技术和政策的共同推动。"));
        articles.add(new SeedArticle("news_seed_10", "全球气候大会聚焦减排，绿色转型成共同议题",
                "目标之外，如何把承诺落实为具体行动更受关注。", "INTL", true,
                "全球气候大会聚焦减排和绿色转型，各国代表围绕能源、交通和适应气候变化等议题展开讨论。\n\n气候议题与每个人的生活并不遥远。从节约用电到绿色出行，日常选择也在积累影响。企业和城市则在寻找更可持续的生产和运营方式。\n\n应对气候变化需要长期合作。目标之外，更重要的是把承诺落实为具体行动，并在过程中不断调整和改进。"));
        articles.add(new SeedArticle("news_seed_11", "马拉松赛事回归，全民健身热情持续升温",
                "从专业选手到首次参赛的跑者，赛道成为城市共享的节日。", "SPORTS", true,
                "马拉松赛事密集回归，城市里的跑步氛围越来越浓。从专业选手到首次参赛的普通跑者，赛道成了大家共同分享的节日。\n\n赛事带来的不只是成绩，还有对健康生活方式的关注。科学训练、合理补给和量力而行，是跑者需要认真对待的事。\n\n对城市而言，一场比赛也是展示公共服务和文明氛围的窗口。赛道内外的细节，往往比成绩更让人记住。"));
        articles.add(new SeedArticle("news_seed_12", "音乐节经济升温，年轻人的周末有了新去处",
                "音乐、草地和朋友，让音乐节成为周末出行的新选择。", "ENT", true,
                "音乐节正在成为年轻人周末出行的新选择。从城市公园到郊外草地，不同风格的音乐把人们聚在一起。\n\n音乐节的变化，也带动了演出、餐饮、交通和文创等周边消费。对主办方来说，内容品质和现场体验，决定了活动能不能留下好口碑。\n\n在热闹之外，安全、秩序和环保同样重要。一场可持续的音乐节，既要有好听的歌，也要有让人放心的组织。"));

        articles.add(new SeedArticle("news_seed_13", "智能穿戴设备走进日常：健康监测成为新卖点",
                "从尝鲜到日常，智能穿戴设备正在更安静地融入生活。", "TECH", false,
                "从手环到手表，智能穿戴设备正在从尝鲜变成日常用品。心率、睡眠、血氧等指标的记录，让健康管理变得更直观。\n\n不过，数据本身不是目的。如何把监测结果变成可执行的建议，并让设备在续航和佩戴舒适度上不打扰生活，才是留住用户的关键。"));
        articles.add(new SeedArticle("news_seed_14", "阅读习惯悄然回归：每天二十分钟的纸质书时光",
                "在碎片化信息之外，越来越多人重新拿起纸质书。", "EDU", false,
                "在碎片化信息之外，越来越多人重新拿起纸质书。通勤路上的一小章，睡前的十几页，阅读正以更轻的方式回到日常。\n\n阅读不需要宏大的计划。每天留出二十分钟，关掉通知，专注于一本书，就能在忙碌中找回一段完整的注意力。"));
        articles.add(new SeedArticle("news_seed_15", "个人理财入门：先做好预算，再谈投资",
                "理财的第一步不是挑选产品，而是看清自己的收支。", "FINANCE", false,
                "理财的第一步不是挑选产品，而是看清自己的收支。把固定支出、弹性消费和储蓄目标分开记录，往往比追求高收益更重要。\n\n在风险承受能力之内做配置，给应急资金留足空间，再考虑长期投资。稳定的习惯，比一次性的冲动决定更有价值。"));
        articles.add(new SeedArticle("news_seed_16", "跨境贸易新观察：中小商家如何走向海外",
                "降低门槛的不只是平台，还有选品、履约和本地化能力。", "INTL", false,
                "跨境电商的门槛在降低，但竞争也在加剧。中小商家要面对的不只是流量，还有选品、物流、支付和售后等一连串环节。\n\n把产品做扎实、把履约做稳定，再结合目标市场的内容和渠道做推广，往往比盲目铺货更有效。走出去，需要耐心，也需要本地化思维。"));
        articles.add(new SeedArticle("news_seed_17", "冰雪运动走入寻常百姓家",
                "场馆和培训资源增加，让更多家庭有机会接触冰雪项目。", "SPORTS", false,
                "随着冰雪场馆和培训资源不断增加，滑雪、滑冰等项目正在走进更多家庭。周末的冰雪课程，成为不少孩子接触运动的新方式。\n\n参与门槛下降后，安全意识和基础教学变得更重要。合适的装备、专业的教练和循序渐进的练习，能让这项运动更长久地陪伴生活。"));
        articles.add(new SeedArticle("news_seed_18", "综艺节目创新：慢节奏内容也能打动观众",
                "把镜头留给真实生活，慢综艺在热闹之外留下余味。", "ENT", false,
                "在快节奏的综艺市场里，一些慢节奏节目反而收获了好口碑。它们把镜头留给真实的生活场景，让嘉宾有空间表达，也让观众愿意停下来看。\n\n慢不等于没有内容。选题是否真诚、叙事是否克制、细节是否动人，决定了节目能不能在热闹之外留下余味。"));
        articles.add(new SeedArticle("news_seed_19", "国产操作系统生态持续完善，办公场景加速适配",
                "常用软件、外设驱动和行业应用，正在一起补齐生态拼图。", "TECH", false,
                "国产操作系统在办公、教育和行业场景中的适配正在加快。越来越多常用软件完成兼容，用户在不改变工作习惯的前提下就能切换。\n\n生态建设是一场长跑。除了基础系统，外设驱动、行业应用和开发者工具同样重要。只有软硬件一起完善，体验才能真正稳定。"));
        articles.add(new SeedArticle("news_seed_20", "科学教育走进中小学课堂，动手实践更受重视",
                "从背知识到做中学，实验和观察让学生更愿意提出问题。", "EDU", false,
                "科学教育正在从背知识转向做中学。简单的实验、观察和动手项目，让学生更容易理解抽象概念，也更愿意提出问题。\n\n课堂之外，科技馆、实验室和家庭小实验都是补充。保护和鼓励好奇心，比提前记住结论更重要。"));
        articles.add(new SeedArticle("news_seed_21", "供应链金融助力中小企业，融资渠道更加多元",
                "围绕真实交易和应收账款，融资不再只依赖抵押物。", "FINANCE", false,
                "中小企业在发展过程中常常面临资金周转压力。供应链金融围绕真实交易和应收账款展开，让融资不再只依赖抵押物和规模。\n\n数字化让订单、物流和回款信息更透明，也让金融机构更有条件判断风险。对中小企业来说，规范经营和数据留存，是获得支持的基础。"));
        articles.add(new SeedArticle("news_seed_22", "文化交流让世界更近：青年眼中的多元碰撞",
                "留学、旅行、比赛和线上社群，让理解发生在具体的人身上。", "INTL", false,
                "不同国家的年轻人通过留学、旅行、比赛和线上社群认识彼此。语言和习俗各不相同，但对音乐、运动和未来的好奇是相通的。\n\n交流的意义不在于消除所有差异，而在于学会理解不同的表达方式。越来越多的青年项目，正在让这种理解发生在具体的人和故事里。"));
        articles.add(new SeedArticle("news_seed_23", "青少年体育教育：让孩子在运动中学会坚持",
                "体育课不只是锻炼身体，也在教孩子如何面对输赢与合作。", "SPORTS", false,
                "体育课不只是锻炼身体，也在教孩子如何面对输赢、如何与同伴合作。跑步、球类和团队项目，都能在规则中培养坚持和责任感。\n\n家长和学校需要给孩子足够的运动时间，也要关注他们的兴趣差异。在安全的前提下多尝试，运动才能成为一生的习惯。"));
        articles.add(new SeedArticle("news_seed_24", "城市书店变身文化空间，阅读与展览相遇",
                "从卖书到提供停留的理由，书店正在成为城市文化的一部分。", "ENT", false,
                "一些城市书店正在从单纯的卖书场所，变成集阅读、展览、咖啡和讲座于一体的文化空间。人们来这里，不只是为了买一本书。\n\n空间的变化也带来了新的经营课题。如何在商业和公共文化之间找到平衡，如何让活动真正服务读者，仍需要持续探索。但至少，书店重新成为城市里值得停留的地方。"));
        articles.add(new SeedArticle("news_seed_25", "人工智能助手正在改变我们的工作方式",
                "从写作到数据整理，工具越方便，越需要清楚的边界。", "TECH", false,
                "人工智能助手正在进入写作、检索、数据整理和日常办公等场景。它擅长处理重复性任务，也能在思路卡住时提供一些参考。\n\n同时，结果需要人来判断和把关。明确问题、核对事实、保护隐私，是使用这类工具时不能省略的步骤。工具越方便，越需要清楚的边界。"));
        articles.add(new SeedArticle("news_seed_26", "终身学习时代，成年人如何安排自己的学习计划",
                "不追求证书，从一个小目标开始，把学习拆成可坚持的节奏。", "EDU", false,
                "离开校园之后，学习更多依靠自我安排。有人用通勤时间听课，有人利用周末备考，也有人从一门兴趣课程开始。\n\n终身学习不一定要追求证书。先设定一个小目标，把学习拆成可坚持的节奏，再根据反馈调整方向，更容易走得更远。"));
        articles.add(new SeedArticle("news_seed_27", "数字人民币试点持续推进，支付场景不断扩展",
                "从零售消费到公共缴费，新场景落地需要安全与便捷并重。", "FINANCE", false,
                "数字人民币的试点场景正在从零售消费扩展到交通、公共缴费和企业结算等领域。对普通用户来说，支付方式多了一种选择。\n\n新场景的落地需要商户、银行和技术服务方的共同配合。安全、便捷和隐私保护，是数字支付被广泛接受的前提，也需要在使用中不断完善。"));
        articles.add(new SeedArticle("news_seed_28", "国际教育交流恢复，留学市场出现新趋势",
                "选校更看重专业匹配、就业前景和生活成本，规划也更早开始。", "INTL", false,
                "随着线下交流和跨境出行逐步恢复，留学市场出现了新的变化。学生和家长在选校时，越来越关注专业匹配、就业前景和生活成本。\n\n留学不再只是走出去，而是更早开始规划学什么、为什么学、学完做什么。理性选择，比盲目追逐排名更重要。"));
        articles.add(new SeedArticle("news_seed_29", "体育消费升级，运动装备走向专业化与日常化",
                "跑鞋、瑜伽垫、骑行装备，既强调性能，也兼顾日常场景。", "SPORTS", false,
                "体育消费正在从专业赛场走向日常生活。跑鞋、瑜伽垫、骑行装备等产品，既强调性能，也兼顾通勤和休闲场景。\n\n消费者愿意为合适的体验买单，但同样看重性价比和耐用度。品牌需要把专业能力转化为日常可感知的细节，而不只是停留在参数上。"));
        articles.add(new SeedArticle("news_seed_30", "咖啡馆里的社交时光：一杯咖啡连接城市生活",
                "朋友小聚、临时办公、独自阅读，都可以在同一张桌子前发生。", "ENT", false,
                "咖啡馆常常是城市里最容易相遇的地方。朋友小聚、临时办公、独自阅读，都可以在同一张桌子前发生。\n\n一杯咖啡连接的不只是味觉，还有人和人之间的节奏。无论是连锁品牌还是街角小店，能在忙碌中提供一段放松的时间，就有了自己的位置。"));

        var base = TimeUtils.now();
        for (int i = 0; i < articles.size(); i++) {
            SeedArticle article = articles.get(i);
            var publishedAt = base.minusHours(i + 1);
            jdbc.update("INSERT IGNORE INTO article(article_id, title, summary, content, cover_url, content_category, push_home, status, published_at, created_at, updated_at) "
                            + "VALUES (?, ?, ?, ?, NULL, ?, ?, 'PUBLISHED', ?, ?, ?)",
                    article.id(), article.title(), article.summary(), article.content(), article.category(),
                    article.pushHome() ? 1 : 0, publishedAt, publishedAt, publishedAt);
        }
    }

    private void seedComments() {
        var base = TimeUtils.now();
        seedComment("news_seed_cmt_01", "news_seed_01", "降噪和续航确实是我最关心的两点，期待更多实测。", base.minusHours(2));
        seedComment("news_seed_cmt_02", "news_seed_01", "空间音频听起来很新鲜，希望价格别太高。", base.minusHours(5));
        seedComment("news_seed_cmt_03", "news_seed_02", "技能提升确实很重要，准备利用周末充充电。", base.minusHours(8));
        seedComment("news_seed_cmt_04", "news_seed_05", "一双舒服的跑鞋，真的能让通勤轻松不少。", base.minusHours(11));
    }

    private void seedComment(String commentId, String articleId, String content, java.time.LocalDateTime createdAt) {
        jdbc.update("INSERT IGNORE INTO article_comment(comment_id, article_id, uid, nickname, content, created_at) VALUES (?, ?, '13800000000', '资讯读者', ?, ?)",
                commentId, articleId, content, createdAt);
    }

    private void seedSlots() {
        seedSlot("slot_news_home_top", "首页信息流广告位", "news_home_top");
        seedSlot("slot_news_article_bottom", "正文底部广告位", "news_article_bottom");
    }

    private void seedSlot(String id, String name, String position) {
        jdbc.update("INSERT IGNORE INTO ad_slot(slot_id, slot_name, position_code, ad_format, width, height, status, sync_status, created_at, updated_at) "
                        + "VALUES (?, ?, ?, 'IMAGE_TEXT', 640, 200, 'ENABLED', 'PENDING', ?, ?)",
                id, name, position, TimeUtils.now(), TimeUtils.now());
    }

    private boolean tableExists(String table) {
        Integer value = jdbc.queryForObject("SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = DATABASE() AND table_name = ?",
                Integer.class, table);
        return value != null && value > 0;
    }

    private boolean columnExists(String table, String column) {
        Integer value = jdbc.queryForObject("SELECT COUNT(*) FROM information_schema.columns WHERE table_schema = DATABASE() AND table_name = ? AND column_name = ?",
                Integer.class, table, column);
        return value != null && value > 0;
    }

    private int count(String sql) {
        Integer value = jdbc.queryForObject(sql, Integer.class);
        return value == null ? 0 : value;
    }

    private record SeedArticle(String id, String title, String summary, String category, boolean pushHome, String content) {
    }
}
