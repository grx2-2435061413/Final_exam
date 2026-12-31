-- 多站点广告生态圈 V3.0：4 个独立 schema + 4 个独立应用账号
CREATE DATABASE IF NOT EXISTS shop_db CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE DATABASE IF NOT EXISTS ad_db CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE DATABASE IF NOT EXISTS news_db CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE DATABASE IF NOT EXISTS video_db CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;

CREATE USER IF NOT EXISTS 'shop_app'@'localhost' IDENTIFIED BY 'Shop_2026';
CREATE USER IF NOT EXISTS 'adhub_app'@'localhost' IDENTIFIED BY 'AdHub_2026';
CREATE USER IF NOT EXISTS 'news_app'@'localhost' IDENTIFIED BY 'News_2026';
CREATE USER IF NOT EXISTS 'video_app'@'localhost' IDENTIFIED BY 'Video_2026';

GRANT ALL PRIVILEGES ON shop_db.* TO 'shop_app'@'localhost';
GRANT ALL PRIVILEGES ON ad_db.* TO 'adhub_app'@'localhost';
GRANT ALL PRIVILEGES ON news_db.* TO 'news_app'@'localhost';
GRANT ALL PRIVILEGES ON video_db.* TO 'video_app'@'localhost';
FLUSH PRIVILEGES;
