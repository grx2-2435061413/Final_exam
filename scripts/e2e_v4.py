import datetime as dt
import json
import urllib.error
import urllib.parse
import urllib.request
from http.cookiejar import CookieJar

SHOP = "http://localhost:18081"
ADHUB = "http://localhost:18082"
NEWS = "http://localhost:18083"
VIDEO = "http://localhost:18084"


class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        return None


class Site:
    def __init__(self, base):
        self.base = base
        self.jar = CookieJar()
        self.opener = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(self.jar))

    def request(self, path, data=None, method=None, headers=None, redirect=True):
        headers = dict(headers or {})
        body = None
        if data is not None:
            headers["Content-Type"] = "application/json"
            body = json.dumps(data).encode("utf-8")
        request = urllib.request.Request(self.base + path, data=body, headers=headers, method=method)
        opener = self.opener
        if not redirect:
            opener = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(self.jar), NoRedirect())
        try:
            with opener.open(request, timeout=30) as response:
                return response.status, dict(response.headers), response.read().decode("utf-8", "replace")
        except urllib.error.HTTPError as error:
            return error.code, dict(error.headers), error.read().decode("utf-8", "replace")

    def json(self, path, data=None, method=None):
        status, headers, body = self.request(path, data=data, method=method)
        try:
            value = json.loads(body)
        except Exception:
            value = {"raw": body}
        if status >= 400:
            raise RuntimeError(f"{self.base}{path} -> {status}: {value}")
        return value

    def drop_session(self):
        for cookie in list(self.jar):
            if cookie.name.endswith("SESSION") or cookie.name == "JSESSIONID":
                self.jar.clear(cookie.domain, cookie.path, cookie.name)


def header(headers, name):
    for key, value in headers.items():
        if key.lower() == name.lower():
            return value
    return ""


def check(condition, message):
    if not condition:
        raise AssertionError(message)
    print("OK  " + message)


def login_user(site, phone="138000", password="123456", remember=False):
    code = site.json("/api/auth/code", {"phone": phone}, "POST")["code"]
    return site.json("/api/auth/login", {
        "phone": phone, "password": password, "code": code, "remember": remember
    }, "POST")


def login_admin(site, username, password="123456", remember=False):
    return site.json("/api/auth/admin-login", {
        "username": username, "password": password, "remember": remember
    }, "POST")


def adhub_login(site, username, role, remember=False):
    return site.json("/api/admin/login", {
        "username": username, "password": "123456", "role": role, "remember": remember
    }, "POST")


def issue_code(site, phone):
    return site.json("/api/auth/code", {"phone": phone}, "POST")["code"]


def request_ad(site, slot, context=None):
    query = {"slotId": slot}
    if context:
        query["contextCategory"] = context
    return site.json("/api/ad?" + urllib.parse.urlencode(query))["ad"]


def impression(site, ad):
    return site.json("/api/ad/impression", {"request_id": ad["request_id"], "ad_id": ad["ad_id"]}, "POST")


def click_and_enter_shop(media_site, ad, shop_site):
    impression(media_site, ad)
    status, headers, _ = media_site.request(
        "/api/ad/click?requestId=" + urllib.parse.quote(ad["request_id"]), redirect=False)
    location = header(headers, "Location")
    check(status == 302 and "/api/auth/ad-landing?token=" in location, "media ad click redirects to signed shop landing")
    parsed = urllib.parse.urlparse(location)
    status, headers, _ = shop_site.request(parsed.path + ("?" + parsed.query if parsed.query else ""), redirect=False)
    check(status == 302 and "product.html?id=" in header(headers, "Location"), "signed ad landing auto-redirects to product")
    return shop_site.json("/api/auth/me")


def main():
    print("== 1. login pages, six-digit phone, auth back guard, remember ==")
    shop = Site(SHOP)
    status, headers, html = shop.request("/login.html", redirect=False)
    check(status == 200 and "no-store" in header(headers, "Cache-Control") and "本次验证码" in html, "shop login page has green captcha and no-store")
    check("演示用户一键登录" in html and "13800000000" not in html, "shop demo login is a button without plaintext credentials")
    check(len(issue_code(shop, "138000")) == 6, "verification code is six digits")
    login_user(shop)
    check(shop.json("/api/auth/me")["uid"] == "138000", "six-digit demo user login")
    status, headers, _ = shop.request("/login.html", redirect=False)
    check(status == 302 and "index.html" in header(headers, "Location"), "logged-in user cannot return to login page")
    remember = Site(SHOP)
    login_user(remember, remember=True)
    remember.drop_session()
    check(remember.json("/api/auth/me")["uid"] == "138000", "shop user remember-me restores session")

    print("== 2. shop user: addresses, checkout order, password change ==")
    templates = shop.json("/api/products")
    check(len(templates) == 30, "shop has 30 products")
    shop.json("/api/products/p_digital_headphone")
    address = shop.json("/api/addresses", {
        "receiver_name": "V4 联调用户", "receiver_phone": "138000", "receiver_address": "V4 测试地址 1 号"
    }, "POST")
    check(address.get("address_id"), "address create")
    duplicate = shop.request("/api/addresses", data={
        "receiver_name": "V4 联调用户", "receiver_phone": "138000", "receiver_address": "V4 测试地址 1 号"
    }, method="POST")
    check(duplicate[0] == 409, "duplicate address is rejected")
    updated = shop.json("/api/addresses/" + address["address_id"], {
        "receiver_name": "V4 联调用户", "receiver_phone": "138000", "receiver_address": "V4 测试地址 1 号（已改）"
    }, "PUT")
    check(updated["receiver_address"].endswith("（已改）"), "address inline update")
    order = shop.json("/api/orders", {
        "items": [{"product_id": "p_digital_headphone", "quantity": 1}],
        "address_id": address["address_id"],
        "receiver_name": "不应采信",
        "receiver_phone": "999999",
        "receiver_address": "不应采信"
    }, "POST")
    check(order["receiver_name"] == "V4 联调用户" and order["receiver_phone"] == "138000", "order uses server-side saved address snapshot")
    check(order["order_id"] and order["items"], "checkout order detail is complete")

    temp = Site(SHOP)
    temp.json("/api/auth/register", {"phone": "139002", "password": "123456", "confirm_password": "123456", "nickname": "改密测试"}, "POST")
    login_user(temp, "139002")
    temp.json("/api/auth/change-password", {"phone": "139002", "password": "654321", "confirm_password": "654321"}, "POST")
    changed = Site(SHOP)
    login_user(changed, "139002", "654321")
    check(changed.json("/api/auth/me")["uid"] == "139002", "standalone change-password flow")

    open_no_auth = shop.request("/api/open/catalog/products")
    check(open_no_auth[0] == 401, "shop open catalog rejects missing app credentials")
    open_auth = shop.request("/api/open/catalog/products?keyword=" + urllib.parse.quote("耳机"), headers={
        "X-App-Id": "shop-app", "X-App-Secret": "shop-secret"
    })
    check(open_auth[0] == 200 and "p_digital_headphone" in open_auth[2], "shop open catalog works with app credentials")

    print("== 3. shop admin: order dates, ship, ad schedule, draft box, admin remember ==")
    sa = Site(SHOP)
    login_admin(sa, "shopadmin", remember=True)
    check(sa.json("/api/admin/me")["role"] == "SITE_ADMIN", "shop admin login")
    check("no-store" in header(sa.request("/login.html", redirect=False)[1], "Cache-Control"), "admin login page no-store")
    status, headers, _ = sa.request("/login.html", redirect=False)
    check(status == 302 and "admin.html" in header(headers, "Location"), "logged-in merchant cannot return to login page")
    today = dt.date.today()
    future = today + dt.timedelta(days=1)
    bad_start = sa.request("/api/admin/orders?start=" + future.isoformat())
    check(bad_start[0] == 400, "order start date cannot be after today")
    bad_range = sa.request("/api/admin/orders?start=2026-01-02&end=2026-01-01")
    check(bad_range[0] == 400, "order end date must be after start")
    check(len(sa.json("/api/admin/orders?phone=138000")) >= 1, "admin order search by phone")
    shipped = sa.json("/api/admin/orders/" + order["order_id"] + "/ship", {}, "POST")
    check(shipped.get("status") == "SHIPPED", "admin ship endpoint")
    past_start = dt.datetime.now() - dt.timedelta(days=1)
    future_start = dt.datetime.now() + dt.timedelta(days=1)
    bad_ad = sa.request("/api/admin/ads", data={
        "ad_name": "V4 日期测试", "title": "日期测试", "description": "x",
        "image_url": "http://localhost:18082/assets/ad-default.svg",
        "landing_url": "http://localhost:18081/product.html?id=p_digital_headphone",
        "target_category_code": "DIGITAL", "billing_mode": "CPC", "bid": 1,
        "budget_total": 100, "budget_daily": 20,
        "start_time": past_start.strftime("%Y-%m-%d %H:%M:%S"),
        "end_time": future_start.strftime("%Y-%m-%d %H:%M:%S")
    }, method="POST")
    check(bad_ad[0] == 400, "ad start time cannot be in the past")
    draft = sa.json("/api/admin/ads", {
        "ad_name": "V4 草稿测试", "title": "草稿测试", "description": "V4 草稿箱测试",
        "image_url": "http://localhost:18082/assets/ad-default.svg",
        "landing_url": "http://localhost:18081/product.html?id=p_digital_headphone",
        "target_category_code": "DIGITAL", "billing_mode": "CPC", "bid": 1,
        "budget_total": 100, "budget_daily": 20,
        "start_time": future_start.strftime("%Y-%m-%d %H:%M:%S"),
        "end_time": (future_start + dt.timedelta(days=30)).strftime("%Y-%m-%d %H:%M:%S"),
        "submit": False
    }, "POST")
    check(draft.get("ad_id") and draft.get("audit_status") == "DRAFT", "shop creates an ad draft")
    ad_list = sa.json("/api/admin/ads")
    check(any(item.get("ad_id") == draft["ad_id"] for item in ad_list.get("ads", [])), "draft is visible in shop ad list")
    sa.json("/api/admin/ads/" + draft["ad_id"] + "/cancel", {}, "POST")
    check(draft["ad_id"] in sa.json("/api/admin/ads").get("cancelled_ad_ids", []), "shop draft cancel")
    check(sa.json("/api/admin/behavior-stats").get("today_views", 0) >= 1, "shop user-data section counts browse events")
    sa.drop_session()
    check(sa.json("/api/admin/me")["role"] == "SITE_ADMIN", "shop merchant remember-me restores session")

    print("== 4. news: ad landing, top bar, admin remember ==")
    news = Site(NEWS)
    login_user(news)
    check(news.json("/api/auth/me")["uid"] == "138000", "news six-digit demo login")
    news_home = news.json("/api/articles?category=HOME&page=1&size=8")
    check(news_home["total"] == 12, "news home has 12 articles")
    news_ad = request_ad(news, "slot_news_home_top")
    check(news_ad is not None, "news home ad request")
    landing = Site(SHOP)
    check(click_and_enter_shop(news, news_ad, landing)["uid"] == "138000", "news ad click auto-logs shop without password")
    check(news.json("/api/articles/news_seed_01")["article_id"] == "news_seed_01", "news article detail")
    na = Site(NEWS)
    login_admin(na, "newsadmin", remember=True)
    check(na.json("/api/auth/me")["type"] == "admin", "news admin login")
    status, headers, _ = na.request("/login.html", redirect=False)
    check(status == 302 and "admin.html" in header(headers, "Location"), "news admin cannot return to login page")
    na.drop_session()
    check(na.json("/api/auth/me")["type"] == "admin", "news admin remember-me restores session")

    print("== 5. video: ad landing, top bar, admin remember ==")
    video = Site(VIDEO)
    login_user(video)
    check(len(video.json("/api/videos")) == 28, "video has 28 videos")
    pre = request_ad(video, "slot_video_preroll", "DIGITAL")
    check(pre is not None, "video pre-roll ad")
    video_landing = Site(SHOP)
    check(click_and_enter_shop(video, pre, video_landing)["uid"] == "138000", "video ad click auto-logs shop without password")
    va = Site(VIDEO)
    login_admin(va, "videoadmin", remember=True)
    check(va.json("/api/auth/me")["type"] == "admin", "video admin login")
    va.drop_session()
    check(va.json("/api/auth/me")["type"] == "admin", "video admin remember-me restores session")

    print("== 6. adhub: B-end login, remember, login guard, role pages ==")
    admin = Site(ADHUB)
    logged = adhub_login(admin, "admin", "PLATFORM_ADMIN", remember=True)
    check(logged["role"] == "PLATFORM_ADMIN", "ad admin login")
    status, headers, _ = admin.request("/index.html", redirect=False)
    check(status == 302 and "system.html" in header(headers, "Location"), "ad admin cannot return to login page")
    admin.drop_session()
    check(admin.json("/api/admin/me")["role"] == "PLATFORM_ADMIN", "ad admin remember-me restores session")

    check(len(admin.json("/api/admin/system/members")) == 3, "ad member management")
    check(len(admin.json("/api/admin/system/ads?status=APPROVED")) >= 1, "ad review management")
    interests = admin.json("/api/admin/system/interests")
    check(isinstance(interests, list), "ad interest archive")
    filtered = admin.json("/api/admin/system/interests?uid=138000&category_code=DIGITAL")
    check(isinstance(filtered, list), "ad interest filters by phone and category")
    check(admin.request("/api/admin/system/interests", data={"uid": "138000"}, method="POST")[0] in (404, 405), "manual interest maintenance is removed")
    stats = admin.json("/api/admin/system/stats")
    check("members" in stats or "ads" in stats, "ad admin data details stats")
    check(isinstance(admin.json("/api/admin/system/settlements"), list), "ad admin finance/settlement")
    path = admin.json("/api/admin/system/user-path?phone=138000")
    check(path.get("phone") == "138000" and isinstance(path.get("timeline"), list), "ad cross-platform user path feature")
    diagnosis = admin.json("/api/admin/system/ad-diagnosis")
    check(isinstance(diagnosis.get("media"), list) and isinstance(diagnosis.get("categories"), list), "ad cross-platform diagnosis feature")

    advertiser = Site(ADHUB)
    adhub_login(advertiser, "advertiser", "ADVERTISER", remember=True)
    check(advertiser.json("/api/admin/me")["role"] == "ADVERTISER", "ad advertiser login")
    check("trend" in advertiser.json("/api/admin/advertiser/user-data"), "advertiser sees ecommerce user data")
    products = advertiser.json("/api/admin/advertiser/products?keyword=" + urllib.parse.quote("耳机"))
    check(any(item["product_id"] == "p_digital_headphone" for item in products), "advertiser product search reaches shop catalog")
    check(isinstance(advertiser.json("/api/admin/advertiser/ads"), list), "advertiser ad list")
    advertiser.drop_session()
    check(advertiser.json("/api/admin/me")["role"] == "ADVERTISER", "advertiser remember-me restores session")

    publisher = Site(ADHUB)
    adhub_login(publisher, "news_pub", "PUBLISHER", remember=True)
    check(publisher.json("/api/admin/me")["role"] == "PUBLISHER", "ad publisher login")
    check("trend" in publisher.json("/api/admin/publisher/stats"), "publisher data page")
    slots = publisher.json("/api/admin/publisher/slots")
    check(len(slots) >= 1, "publisher slot setting list")
    created_slot = publisher.json("/api/admin/publisher/slots", {
        "slot_name": "V4 联调测试位", "position_code": "test_v4_slot", "ad_format": "IMAGE_TEXT",
        "width": 300, "height": 100, "status": "DISABLED"
    }, "POST")
    check(created_slot.get("slot_id") or created_slot.get("id"), "publisher slot create")
    slot_id = created_slot.get("slot_id") or created_slot.get("id")
    publisher.json("/api/admin/publisher/slots/" + urllib.parse.quote(str(slot_id)), method="DELETE")
    check(all(str(s.get("slot_id") or s.get("id")) != str(slot_id) for s in publisher.json("/api/admin/publisher/slots")), "publisher slot delete")
    publisher.drop_session()
    check(publisher.json("/api/admin/me")["role"] == "PUBLISHER", "publisher remember-me restores session")
    other_publisher = Site(ADHUB)
    adhub_login(other_publisher, "video_pub", "PUBLISHER")
    check(other_publisher.json("/api/admin/me")["role"] == "PUBLISHER", "second publisher account uses the same page/auth")

    print("ALL V4 FLOW CHECKS PASSED")


if __name__ == "__main__":
    main()
