# 多站点广告精准投放生态圈（最小可运行版）

这是按《需求分析 V2.0》实现的第一版可运行程序。目标是先跑通“电商浏览 → 广告平台匹配 → 媒体广告 → 曝光/点击 → 计费/结算”的闭环，不追求一次做完需求分析里的全部页面和高级功能。

需求分析原文同步在 [`docs/requirements-v2.md`](docs/requirements-v2.md)。

## 1. 当前运行地址（本机）

当前开发环境使用 Tomcat 9 + 端口 `18080`，因为本机 `8080` 已被其他进程占用。

| 站点 | 地址 |
| --- | --- |
| 统一账号中心 | http://localhost:18080/passport/ |
| 电商平台 | http://localhost:18080/shop/ |
| 广告平台 | http://localhost:18080/ad/ |
| 新闻媒体站 | http://localhost:18080/news/ |
| 视频媒体站 | http://localhost:18080/video/ |

三个 C 端站点都必须先通过统一账号中心登录。直接访问站点首页会被重定向到统一登录页，登录后自动回到原页面。

### 演示账号（密码均为 `123456`）

| 账号 | 场景 | 入口 |
| --- | --- | --- |
| `demo` | 普通用户（三端共享同一 UID） | 任意 C 端站点，自动跳统一登录 |
| `shopadmin` | 电商管理员 | `/shop/admin-login.html` |
| `admin` | 广告平台系统管理员 | `/ad/` |
| `advertiser` | 电商会员的广告投放商 | `/ad/` |
| `newsadmin` | 新闻媒体管理员 | `/news/admin-login.html` |
| `news_pub` | 新闻广告位提供者 | `/ad/` |
| `videoadmin` | 视频媒体管理员 | `/video/admin-login.html` |
| `video_pub` | 视频广告位提供者 | `/ad/` |

## 2. 技术栈与模块

- Java 17 编译，实际运行环境测试为 JDK 21
- Spring Boot 2.7.18（WAR 部署）
- Tomcat 9（使用 `javax.servlet`，不要部署到 Tomcat 10+）
- MySQL 8
- JdbcTemplate + `schema.sql` 初始化
- 原生 HTML/CSS/JS，无 Node 构建依赖
- 五个独立 WAR，五个独立数据库 schema

| 模块 | WAR 名 | Context | 数据库 | 说明 |
| --- | --- | --- | --- | --- |
| passport | `passport.war` | `/passport` | `passport_db` | C 端账号、登录、单点登录、全局 UID |
| shop | `shop.war` | `/shop` | `shop_db` | 商品、搜索、下单、浏览行为上报 |
| adhub | `ad.war` | `/ad` | `ad_db` | 会员、广告、审核、兴趣、匹配、计费、结算 |
| news | `news.war` | `/news` | `news_db` | 新闻内容、广告位、广告展示与事件上报 |
| video | `video.war` | `/video` | `video_db` | 视频内容、广告位、广告展示与事件上报 |

## 3. 当前已经实现的基本功能

### 统一账号

- 注册、登录、退出
- 电商、新闻、视频三端共享同一账号与 UID
- 一次性票据完成跨站单点登录
- 业务站点各自保存本地 `site_user`，不保存 C 端密码
- 每个站点只连接自己的数据库

### 电商平台

- 商品列表、搜索、分类筛选、商品详情
- 打开商品详情自动产生 `VIEW_PRODUCT` 行为并上报广告平台
- 模拟下单并产生 `PLACE_ORDER` 行为
- 我的订单
- 电商管理员：商品新增/编辑/上下架、查看订单、查看行为上报记录
- 电商后台的“广告投放平台”入口跳转到广告平台投放商后台
- 行为上报失败会保留本地事件并定时重试

### 广告平台

- 三种 B 端身份：平台管理员、广告投放商、广告位提供者
- 管理员：会员新增/启用/禁用、广告审核通过/驳回、用户兴趣查询与人工维护、广告数据总览、结算生成与确认
- 广告投放商：创建广告（图文、单目标类目、CPM/CPC）、提交审核、暂停/恢复、查看自己的广告与消费
- 广告位提供者：查看本媒体广告位、曝光/点击、广告消费和应结收入、结算单
- 广告平台 OpenAPI：
  - 电商行为事件上报
  - 媒体广告位同步
  - 媒体广告请求与按 UID/兴趣匹配
  - 媒体曝光/点击事件与计费
- CPM/CPC 两种计费方式
- 曝光、点击、计费记录、日结算单
- 默认平台服务费率 10%，可配置
- 预置广告：运动类 CPC 广告、美妆类 CPM 广告

### 新闻媒体站

- 新闻首页、分类/关键词筛选、文章详情
- 首页广告位、文章底部广告位
- 用户点击广告后，媒体服务端上报点击并 302 跳转电商商品页
- 曝光/点击事件本地 outbox + 失败重试
- 新闻管理员：文章新增/编辑/发布/下架、广告位新增/启停/同步
- 使用 `news_pub` 在广告平台查看本媒体广告位与结算

### 视频媒体站

- 视频首页、分类/关键词筛选、视频播放页
- 首页信息流广告位、播放页右侧广告位
- 视频附件 `media/sample.mp4`（CC0 示例视频）
- 视频管理员：视频新增/编辑/发布/下架、广告位管理
- 使用 `video_pub` 在广告平台查看本媒体广告位与结算

## 4. 第一版暂未包含

以下属于需求分析中的后续迭代，不影响当前基本闭环：

- 购物车与 `ADD_CART` 行为事件；`SEARCH` 行为目前只在前端搜索筛选，暂未上报
- 广告审核通过后的内容编辑、预算修改和重新审核流程
- 媒体后台本地“广告收入”页面（当前通过广告平台 `news_pub`/`video_pub` 查看）
- 新闻/视频封面上传，视频上传文件管理（视频目前填写 URL，内置了示例视频）
- 商品图片上传（当前使用占位图/空图 URL）
- 媒体内容审核流（当前管理员直接发布，不开放 UGC）
- 跨站实时单点登出（当前退出当前站点并注销统一账号中心会话）
- 高级分析、导出、转化归因、频控/反作弊

## 5. 本地启动与构建

### 5.1 前置条件

- JDK 17 或更高（本机测试 JDK 21）
- Maven 3.8+
- Tomcat 9
- MySQL 8

本地第一次启动需要先创建 5 个 schema 和 5 个数据库用户：

```sql
-- database/init.sql
CREATE DATABASE IF NOT EXISTS passport_db CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE DATABASE IF NOT EXISTS shop_db CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE DATABASE IF NOT EXISTS ad_db CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE DATABASE IF NOT EXISTS news_db CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE DATABASE IF NOT EXISTS video_db CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
-- 用户和授权见 database/init.sql
```

> 当前机器上为了不修改你原来 `MySQL80` 服务的 root 密码，项目额外启动了一个本地开发 MySQL 实例：端口 `3307`，数据目录 `runtime/mysql-data`，root 无密码。数据库和用户已按 `database/init.sql` 创建。  
> 在别的机器或腾讯服务器上，使用你自己的 MySQL，修改启动环境变量即可，不需要复制 `runtime` 目录。

### 5.2 编译

在项目根目录执行：

```powershell
mvn clean package -DskipTests
```

或者直接使用本机脚本：

```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\build.ps1
powershell -ExecutionPolicy Bypass -File .\scripts\restart-local.ps1
```

`restart-local.ps1` 会把最新 WAR 复制到 `runtime/tomcat-18080/webapps` 并重启本机 Tomcat，默认使用 `18080` 端口和 `3307` 数据库端口；也可以在调用时传入 `-HttpPort`、`-DbPort`。

本机开发用的 MySQL 数据目录在 `runtime/mysql-data`。机器重启后如果 `3307` 端口没有监听，可先运行：

```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\start-mysql.ps1
```

## 9. 三分钟演示路径

1. 打开 `http://localhost:18080/shop/`，用 `demo / 123456` 登录。
2. 在商城打开“轻量缓震跑鞋”（运动户外类），行为事件会立即上报；后台可在“行为上报记录”看到。
3. 打开 `http://localhost:18080/news/`，应看到运动户外广告；打开 `http://localhost:18080/video/` 也会看到同类广告。
4. 点击广告，会先经过媒体点击上报接口，再跳转到电商商品详情页。
5. 用 `advertiser / 123456` 登录广告平台，在“广告投放”中创建并提交一条广告；用 `admin / 123456` 在“广告审核”中通过，再用一个浏览过对应类目的新用户访问媒体即可看到新广告。
6. 用 `news_pub / 123456` 在广告平台查看曝光/点击、消费和结算单。

产物：

```text
passport/target/passport.war
shop/target/shop.war
adhub/target/ad.war
news/target/news.war
video/target/video.war
```

### 5.3 部署到 Tomcat 9

把五个 WAR 复制到 Tomcat 的 `webapps` 目录。WAR 文件名决定 context：

- `passport.war` → `/passport`
- `shop.war` → `/shop`
- `ad.war` → `/ad`
- `news.war` → `/news`
- `video.war` → `/video`

启动 Tomcat 前设置环境变量：

```powershell
$env:JAVA_HOME = 'D:\environment'
$env:CATALINA_HOME = 'D:\apache-tomcat-9.0.123-windows-x64\apache-tomcat-9.0.123'
$env:CATALINA_BASE = 'C:\ad-ecosystem\runtime\tomcat-base'
$env:GATEWAY_BASE_URL = 'http://localhost:8080'
$env:DB_HOST = 'localhost'
$env:DB_PORT = '3306'
$env:PASSPORT_DB_USER = 'passport_app'
$env:PASSPORT_DB_PASSWORD = '...'
$env:SHOP_DB_USER = 'shop_app'
$env:SHOP_DB_PASSWORD = '...'
$env:ADHUB_DB_USER = 'adhub_app'
$env:ADHUB_DB_PASSWORD = '...'
$env:NEWS_DB_USER = 'news_app'
$env:NEWS_DB_PASSWORD = '...'
$env:VIDEO_DB_USER = 'video_app'
$env:VIDEO_DB_PASSWORD = '...'
```

然后启动：

```powershell
& "$env:CATALINA_HOME\bin\startup.bat"
```

**GATEWAY_BASE_URL 必须填写对外可访问的统一入口地址。** 它用于 Passport 回调、SSO 跳转和广告落地页；使用域名后，Cookie 与回调地址都会按这个地址生成。建议上线时统一使用一个域名和五个 context，例如：

```text
https://your-domain.example/passport
https://your-domain.example/shop
https://your-domain.example/ad
https://your-domain.example/news
https://your-domain.example/video
```

### 5.4 数据库账号配置

每个模块只连接自己的 schema，默认配置在各自 `src/main/resources/application.yml`，可以用环境变量覆盖：

| 环境变量 | 默认值 | 说明 |
| --- | --- | --- |
| `DB_HOST` | `localhost` | MySQL 地址 |
| `DB_PORT` | `3307` | 本机开发实例端口；普通 MySQL 使用 `3306` |
| `PASSPORT_DB_USER` / `PASSPORT_DB_PASSWORD` | `passport_app` / `Passport_2026` | 统一账号中心数据库账号 |
| `SHOP_DB_USER` / `SHOP_DB_PASSWORD` | `shop_app` / `Shop_2026` | 电商数据库账号 |
| `ADHUB_DB_USER` / `ADHUB_DB_PASSWORD` | `adhub_app` / `AdHub_2026` | 广告平台数据库账号 |
| `NEWS_DB_USER` / `NEWS_DB_PASSWORD` | `news_app` / `News_2026` | 新闻数据库账号 |
| `VIDEO_DB_USER` / `VIDEO_DB_PASSWORD` | `video_app` / `Video_2026` | 视频数据库账号 |
| `GATEWAY_BASE_URL` | `http://localhost:8080` | 五个 context 的统一对外入口 |
| `SHOP_APP_ID` / `SHOP_APP_SECRET` | `shop-app` / `shop-secret` | 电商会员接口凭证 |
| `NEWS_APP_ID` / `NEWS_APP_SECRET` | `news-app` / `news-secret` | 新闻会员接口凭证 |
| `VIDEO_APP_ID` / `VIDEO_APP_SECRET` | `video-app` / `video-secret` | 视频会员接口凭证 |

广告平台初始会员凭证与上面保持一致；如果修改了会员凭证，需要同时修改广告平台 `member` 表中对应值。

## 6. 接口速览

| 方向 | 接口 | 说明 |
| --- | --- | --- |
| 电商 → 广告平台 | `POST /ad/openapi/behavior/events` | 行为事件 |
| 媒体 → 广告平台 | `POST /ad/openapi/slots/sync` | 广告位同步 |
| 媒体 → 广告平台 | `POST /ad/openapi/ads/request` | 广告请求与匹配 |
| 媒体 → 广告平台 | `POST /ad/openapi/ads/events` | 曝光/点击与计费 |
| 业务站点 → 统一账号 | `/passport/authorize`、`/passport/sso/callback`、`/passport/api/ticket/verify` | 单点登录 |

OpenAPI 使用 `X-App-Id` / `X-App-Secret` 请求头。广告、行为、事件、账单都保留在广告平台自己的数据库中，业务站点不跨库访问。

## 7. 后续迭代建议

1. 先补购物车与 `ADD_CART`、搜索类目 `SEARCH` 事件，使需求 V2.0 的兴趣权重完整。
2. 补广告审核通过后的编辑/预算变更流程。
3. 给媒体后台补本地“广告数据”页面，直接调用广告平台只读报表接口。
4. 抽象 Flyway/Liquibase 数据库迁移，替代仅靠 `CREATE TABLE IF NOT EXISTS` 的初始化方式。
5. 生产环境替换演示密码、接入 HTTPS、Nginx、MySQL 独立账号、日志与备份。

## 8. 已做的自动化冒烟测试

`scripts/e2e_smoke.py`、`scripts/e2e_flow.py`、`scripts/e2e_more.py` 是用 Python 标准库写的 HTTP 冒烟脚本，覆盖：

- 统一账号登录与三端单点登录
- UID 兴趣 → 新闻/视频广告匹配
- 曝光/点击 → CPM/CPC 计费
- 广告创建/提交/审核
- 结算生成/确认
- 商品下单

运行：

```powershell
python .\scripts\e2e_smoke.py
python .\scripts\e2e_flow.py
python .\scripts\e2e_more.py
```

脚本中的地址目前指向 `http://localhost:18080`；部署到其他地址时先修改脚本顶部的 `BASE`。
