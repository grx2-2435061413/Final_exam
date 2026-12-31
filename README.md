# 多站点广告生态圈 V3.0（四平台功能向迭代）

本版本按 `需求分析V3.0` 迭代，仍属于功能向版本，不是最终成品。统一账号中心（Passport）已经废除，系统改为四个独立平台、四个端口：简购商城、广告平台、今日资讯、微风视频。

## 1. 当前运行地址

当前本机使用一个 Tomcat 实例中的四个 Service，各自监听一个端口：

| 平台 | 地址 |
| --- | --- |
| 简购商城 | http://localhost:18081/ |
| 广告平台 | http://localhost:18082/ |
| 今日资讯 | http://localhost:18083/ |
| 微风视频 | http://localhost:18084/ |

> 四个平台不再共用 18080/同一个 context；每个平台以 `ROOT.war` 部署到独立的 Service。四个平台使用不同的 Tomcat Session Cookie 名称（`SHOP_SESSION` / `ADHUB_SESSION` / `NEWS_SESSION` / `VIDEO_SESSION`），同一浏览器可以同时保持四个平台的登录状态，不会互相覆盖。

## 2. 账号规则

- 三个前台平台各自拥有独立的 `site_user` 表和登录/注册页面。
- 手机号是普通用户的唯一标识（`uid` 直接就是手机号）。
- 同一手机号可以在三个平台分别注册；注册后用同一手机号在三个平台登录，广告匹配才能串联。
- 自动用户名规则：每个平台自己的 `user1`、`user2`、`user3`……
- 每个平台只有一个系统分配的管理员账号，管理员不能注册：
  - 简购商城：`shopadmin / 123456`，角色“商家”
  - 今日资讯：`newsadmin / 123456`，角色“新闻管家”
  - 微风视频：`videoadmin / 123456`，角色“视频管家”
- 广告平台仍使用独立的 B 端账号：`admin / 123456`、`advertiser / 123456`、`news_pub / 123456`、`video_pub / 123456`。
- 为方便联调，三个平台都预置了手机号 `13800000000 / 123456`（用户名 `user1`）。也可以用新手机号注册。
- 登录验证码为本地演示方式：点“获取验证码”后页面会显示 6 位验证码，有效期 60 秒，生产环境需要替换成短信服务。
- 密码连续错误 3 次会锁定并要求前往忘记密码；勾选“7 天内自动登录”会写入 7 天有效的记住登录 Cookie。
- 前台页面不提供后台入口，后台页面也不提供前台入口；后台只能通过登录页切换角色进入。后台到广告平台对应账号的跳转保留。

## 3. 各平台功能

### 3.1 简购商城（18081）

前台：

- 六个商品分类：服装、数码、家居、食品、图书、体育。
- 分类按钮 + 分类选择 + 关键词搜索。
- 首页一排 5 个商品并分页（当前每页 10 个）。
- 商品详情、数量选择、加入购物车、立即购买。
- 购物车：修改数量、删除、合计、结算。
- 我的订单、订单详情页（订单号、商品、数量、单价、总额、收货信息、状态、时间）。
- 浏览/点击商品、搜索、加购、下单都会向广告平台上报行为。
- 登录、注册、忘记密码、退出登录。

商家后台（仅 `shopadmin`）：

- 左侧“商品管理 / 订单管理 / 广告管理”。
- 商品管理：新增、修改、上架、下架。
- 订单管理：按时间、用户手机号检索，查看明细，发货。
- 广告管理：今日商品浏览/点击、近 7 天统计图；广告投放金额；调用广告平台会员接口查看/创建/提交/暂停广告；跳到广告投放商账号。
- 不再展示原始行为日志。

### 3.2 今日资讯（18083）

前台：

- 搜索新闻标题、摘要、正文。
- 七个分类：首页、科技、教育、财经、国际、体育、娱乐。
- 一行一条新闻，可分页；首页只展示推送至首页的已发布新闻。
- 首页广告以新闻样式插入列表中。
- 新闻详情：正文、正文后广告、收藏、评论。
- 收藏夹、退出登录。
- 新闻分类与商品类目的广告上下文映射：TECH→DIGITAL、EDU→BOOKS、FINANCE→BOOKS、INTL→BOOKS、SPORTS→SPORTS、ENT→FOOD。

新闻管家后台（仅 `newsadmin`）：

- 左侧“新闻管理 / 广告位管理”。
- 新闻管理：新增、删除、草稿编辑、发布、推送首页；发布后不可修改。
- Word 导入：支持 `.docx`，服务端解析段落并填入正文。
- 广告位管理：新增、删除、启用/停用、同步；收入明细文字 + 近 7 天图表。
- 可跳转到 `news_pub` 广告位提供者账号。

### 3.3 微风视频（18084）

前台：

- 左侧七个分类：首页、科普、娱乐、教育、数码、体育、游戏。
- 顶部历史记录、收藏夹、搜索框。
- 一行 4 个视频；广告与视频卡片同尺寸，插在信息流中。
- 视频详情：先展示 5 秒静态广告（无广告时直接播放）；带评论、收藏、相关推荐。
- 相关推荐右侧同样插入同尺寸广告。
- 历史记录只保留最近 7 天；收藏夹可查看收藏视频。
- 视频分类与商品类目的广告上下文映射：SCIENCE→BOOKS、ENT→FOOD、EDU→BOOKS、DIGITAL→DIGITAL、SPORTS→SPORTS、GAME→DIGITAL。

视频管家后台（仅 `videoadmin`）：

- 左侧“视频管理 / 广告位管理”。
- 视频管理：新增、删除、草稿编辑、发布；发布后不可修改。
- 广告位管理：新增、删除、启停、收入明细与近 7 天图表。
- 可跳转到 `video_pub` 广告位提供者账号。

### 3.4 广告平台（18082）

本次只做 V3.0 需要的必要兼容：

- `uid` 现在使用手机号。
- 行为事件新增 `CLICK_PRODUCT`；支持 `SEARCH` 无类目的上报。
- 广告请求支持 `context_category`：优先匹配新闻/视频内容关联类目，没有可用广告时再回落到用户浏览兴趣。
- 新增会员 OpenAPI，用于商城后台复用广告投放功能；新增媒体 OpenAPI，用于今日资讯/微风视频后台读取收入统计。
- 预置 6 个商品类目、10 条广告、3 个媒体会员。
- 广告平台自己的 B 端登录、审核、会员、兴趣、结算页面保留。

## 4. 数据与演示资源

- 商品：30 条，六类各 5 条；首页包含耳机商品 `p_digital_headphone`。
- 新闻：30 条，含耳机科技文章并推送首页。
- 视频：28 条，含耳机相关视频并推送首页；视频文件使用 `video/src/main/resources/static/media/sample.mp4`。
- 广告：10 条，覆盖六个商品类目，含 CPC 和 CPM 多种出价。
- 所有数据量均不超过 50 条，且比 V2.0 的演示数据更充足。

## 5. 构建与运行

### 5.1 数据库

本地开发用 MySQL 实例仍在 3307 端口，数据目录为 `runtime/mysql-data`。启动：

```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\start-mysql.ps1
```

初始化 SQL 在 `database/init.sql`，包含 4 个 schema 和 4 个应用账号。旧版 `passport_db` 已不再需要。

### 5.2 构建

```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\build.ps1
```

产物：

```text
shop/target/shop.war
adhub/target/ad.war
news/target/news.war
video/target/video.war
```

### 5.3 启动四个端口

```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\start-local.ps1
```

或只启动 Tomcat：

```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\restart-local.ps1
```

脚本会：

- 生成/更新 `runtime/tomcat-v3` 基础目录；
- 把 4 个 WAR 以 `ROOT.war` 复制到四个 appBase；
- 启动带四个 Service 的 Tomcat；
- 设置 `ADHUB_BASE_URL`、`SHOP_BASE_URL`、`NEWS_BASE_URL`、`VIDEO_BASE_URL`；
- 停止旧 V3 实例。

停止：

```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\stop-local.ps1
```

四端需要分别启动；请保持启动终端打开。若 MySQL 3307 已在运行，`start-mysql.ps1` 会自动跳过。

## 6. 关键环境变量

| 环境变量 | 默认值 | 说明 |
| --- | --- | --- |
| `DB_HOST` / `DB_PORT` | `localhost` / `3307` | 本机开发 MySQL；生产用实际地址和端口 |
| `SHOP_DB_USER` / `SHOP_DB_PASSWORD` | `shop_app` / `Shop_2026` | 商城数据库 |
| `ADHUB_DB_USER` / `ADHUB_DB_PASSWORD` | `adhub_app` / `AdHub_2026` | 广告平台数据库 |
| `NEWS_DB_USER` / `NEWS_DB_PASSWORD` | `news_app` / `News_2026` | 新闻数据库 |
| `VIDEO_DB_USER` / `VIDEO_DB_PASSWORD` | `video_app` / `Video_2026` | 视频数据库 |
| `SHOP_BASE_URL` | `http://localhost:18081` | 商城对外地址 |
| `ADHUB_BASE_URL` | `http://localhost:18082` | 广告平台对外地址 |
| `NEWS_BASE_URL` | `http://localhost:18083` | 新闻对外地址 |
| `VIDEO_BASE_URL` | `http://localhost:18084` | 视频对外地址 |
| `SHOP_APP_ID` / `SHOP_APP_SECRET` | `shop-app` / `shop-secret` | 商城会员 API 凭证 |
| `NEWS_APP_ID` / `NEWS_APP_SECRET` | `news-app` / `news-secret` | 新闻媒体 API 凭证 |
| `VIDEO_APP_ID` / `VIDEO_APP_SECRET` | `video-app` / `video-secret` | 视频媒体 API 凭证 |

广告平台网站地址、商城地址等均由这些 base URL 驱动；部署到腾讯服务器时改环境变量即可，不需要改 Java 代码。

## 7. 演示路径

1. 打开 `http://localhost:18081/`，用 `13800000000 / 123456` 登录。
2. 在商城打开“无线降噪耳机”，可以加购或购买；订单页能看到完整订单信息。
3. 打开 `http://localhost:18083/`，用同一手机号登录（或先注册同手机号）；首页应出现耳机类广告。
4. 点击新闻详情，正文后会出现与新闻内容匹配的广告；评论、收藏均可使用。
5. 打开 `http://localhost:18084/`，用同一手机号登录；首页应有耳机视频和广告，视频详情先出现 5 秒广告，右侧有相关推荐及广告。
6. 用 `shopadmin` 登录商城后台，在“广告管理”查看商品浏览/点击趋势、广告投放数据和广告创建；用 `admin` 登录广告平台审核。
7. 用 `newsadmin` / `videoadmin` 查看新闻/视频后台与收入明细；后台广告账号跳转分别使用 `news_pub` / `video_pub`。

## 8. 自动化联调

`scripts/e2e_v3.py` 覆盖本轮主要流程：商城登录/购物车/下单/发货、后台广告代理、广告平台审核、新闻登录/广告/评论/收藏、视频登录/历史/收藏/评论/广告、媒体收入、Word 导入、草稿/发布/不可编辑、记住登录和三次锁定。

```powershell
python .\scripts\e2e_v3.py
```

脚本会写入测试广告、订单、评论等数据，演示前建议重置数据库。

## 9. 当前已知取舍

- 验证码是演示环境直接返回的，未接短信服务。
- 新闻 Word 导入只支持 `.docx`。
- 视频使用一个内置示例文件，真实上传/转码未实现。
- 广告平台后台本身仍沿用 V2.0 的主要界面，只做手机号、上下文匹配、会员/媒体接口的兼容扩展。
- 仍未做真实支付、内容审核流、短信服务、对象存储、生产级日志与备份。
- 这是 V3.0 需求的功能向迭代，不是最终上线成品。

## 10. 需求文档

- V2.0：`docs/requirements-v2.md`
- V3.0：`docs/requirements-v3.md`
- V3.0 手绘界面参考：`docs/v3/`
- V3.0 集成联调记录：`docs/v3-test-report.md`
