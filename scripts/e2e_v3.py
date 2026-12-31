import json
import os
import uuid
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

    def request(self, path, data=None, method=None, headers=None, raw=None, content_type=None, redirect=True):
        headers = dict(headers or {})
        body = raw
        if data is not None:
            headers["Content-Type"] = "application/json"
            body = json.dumps(data).encode("utf-8")
        if content_type:
            headers["Content-Type"] = content_type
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


def login_user(site, phone="13800000000", password="123456", remember=False):
    code = site.json("/api/auth/code", {"phone": phone}, "POST")["code"]
    return site.json("/api/auth/login", {
        "phone": phone, "password": password, "code": code, "remember": remember
    }, "POST")


def login_admin(site):
    return site.json("/api/auth/admin-login", {"username": "shopadmin", "password": "123456"}, "POST")


def adhub_login(site, username):
    return site.json("/api/admin/login", {"username": username, "password": "123456"}, "POST")


def impression(site, ad):
    return site.json("/api/ad/impression", {"request_id": ad["request_id"], "ad_id": ad["ad_id"]}, "POST")


def request_ad(site, slot, context=None):
    query = {"slotId": slot}
    if context:
        query["contextCategory"] = context
    return site.json("/api/ad?" + urllib.parse.urlencode(query))["ad"]


def multipart(site, path, filename, payload):
    boundary = "----v3" + uuid.uuid4().hex
    parts = [
        f"--{boundary}\r\n".encode(),
        f'Content-Disposition: form-data; name="file"; filename="{filename}"\r\n'.encode(),
        b"Content-Type: application/octet-stream\r\n\r\n",
        payload,
        b"\r\n",
        f"--{boundary}--\r\n".encode(),
    ]
    return site.request(path, raw=b"".join(parts), method="POST", content_type=f"multipart/form-data; boundary={boundary}")


def check(condition, message):
    if not condition:
        raise AssertionError(message)
    print("OK  " + message)


def main():
    print("== 1. shop user / cart / order ==")
    shop = Site(SHOP)
    login_user(shop)
    products = shop.json("/api/products")
    check(len(products) == 30, "shop has 30 products")
    check(products[0]["product_id"] == "p_digital_headphone", "shop home starts with headphone")
    product = shop.json("/api/products/p_digital_headphone")
    check(product["name"] == "无线降噪耳机", "product detail works")
    shop.json("/api/products/p_digital_headphone/click", {"product_id": "p_digital_headphone"}, "POST")
    shop.json("/api/behavior", {"event_type": "SEARCH", "category_code": "DIGITAL"}, "POST")
    shop.json("/api/cart", {"product_id": "p_digital_headphone", "quantity": 1}, "POST")
    cart = shop.json("/api/cart")
    check(len(cart) == 1 and cart[0]["product_id"] == "p_digital_headphone", "cart add/list works")
    order = shop.json("/api/orders", {
        "items": [{"product_id": "p_digital_headphone", "quantity": 1}],
        "receiver_name": "V3 联调用户",
        "receiver_phone": "13800000000",
        "receiver_address": "测试地址 1 号"
    }, "POST")
    check(order["order_id"] and order["items"] and order["total_amount"], "order detail is complete")
    check(len(shop.json("/api/orders")) >= 1, "my orders contains order")
    check(shop.json("/api/auth/me")["uid"] == "13800000000", "user identity is phone")

    print("== 2. shop admin / ad proxy ==")
    sa = Site(SHOP)
    login_admin(sa)
    check(sa.json("/api/admin/me")["role"] == "SITE_ADMIN", "shop admin me")
    behavior_stats = sa.json("/api/admin/behavior-stats")
    check("trend" in behavior_stats and len(behavior_stats["trend"]) == 7, "shop 7-day behavior trend")
    check(sa.json("/api/admin/ad-stats")["ad_total"] >= 10, "shop sees ad stats through member API")
    ad = sa.json("/api/admin/ads", {
        "ad_name": "V3 联调测试广告",
        "title": "耳机联调测试广告",
        "description": "由商城后台通过会员接口创建。",
        "image_url": "http://localhost:18082/assets/ad-digital.svg",
        "landing_url": "http://localhost:18081/product.html?id=p_digital_headphone",
        "target_category_code": "DIGITAL",
        "billing_mode": "CPC",
        "bid": 1.5,
        "budget_total": 1000,
        "budget_daily": 200,
        "start_time": "2026-12-30 00:00:00",
        "end_time": "2027-12-31 23:59:59",
        "submit": True
    }, "POST")
    check(ad.get("ad_id"), "shop admin created an ad")
    order_id = order["order_id"]
    check(len(sa.json("/api/admin/orders?phone=13800000000")) >= 1, "admin order search by phone")
    shipped = sa.json("/api/admin/orders/" + order_id + "/ship", {}, "POST")
    check(shipped.get("status") == "SHIPPED", "admin can ship")

    print("== 3. ad hub review ==")
    ah = Site(ADHUB)
    adhub_login(ah, "admin")
    pending = ah.json("/api/admin/system/ads?status=PENDING")
    target = next((item for item in pending if item["ad_id"] == ad["ad_id"]), None)
    check(target is not None, "new ad appears in pending review")
    ah.json("/api/admin/system/ads/" + ad["ad_id"] + "/review", {"action": "APPROVE"}, "POST")
    check(any(item["ad_id"] == ad["ad_id"] for item in ah.json("/api/admin/system/ads?status=APPROVED")), "ad approved")

    print("== 4. news ==")
    news = Site(NEWS)
    login_user(news)
    home = news.json("/api/articles?category=HOME&page=1&size=8")
    check(home["total"] == 12 and home["items"][0]["article_id"] == "news_seed_01", "news home headphone article first")
    ad1 = request_ad(news, "slot_news_home_top")
    check(ad1 is not None, "news home has matched ad")
    impression(news, ad1)
    click = news.request("/api/ad/click?requestId=" + urllib.parse.quote(ad1["request_id"]), redirect=False)
    check(click[0] == 302 and "product.html" in click[1].get("Location", click[1].get("location", "")), "ad click redirects to shop product")
    article = news.json("/api/articles/news_seed_01")
    check(article["context_category"] == "DIGITAL", "news context mapping TECH->DIGITAL")
    context_ad = request_ad(news, "slot_news_article_bottom", "FOOD")
    check(context_ad is None or context_ad["ad_id"] == "ad_food_coffee", "article context prioritizes related ad")
    news.json("/api/articles/news_seed_01/comments", {"content": "V3 联调评论"}, "POST")
    check(len(news.json("/api/articles/news_seed_01/comments")) >= 1, "news comment list")
    fav = news.json("/api/articles/news_seed_01/favorite", {}, "POST")
    check("favorited" in fav, "news favorite toggle")
    check(len(news.json("/api/favorites")) >= 1, "news favorites list")

    print("== 5. video ==")
    video = Site(VIDEO)
    login_user(video)
    videos = video.json("/api/videos")
    check(len(videos) == 28 and videos[0]["video_id"] == "v_dig_01", "video home headphone first")
    detail = video.json("/api/videos/v_dig_01")
    check(detail["title"].startswith("无线耳机"), "video detail")
    check(len(video.json("/api/history")) >= 1, "video history")
    video.json("/api/videos/v_dig_01/comments", {"content": "V3 联调视频评论"}, "POST")
    check(len(video.json("/api/videos/v_dig_01/comments")) >= 1, "video comment")
    video.json("/api/videos/v_dig_01/favorite", {}, "POST")
    check(len(video.json("/api/favorites")) >= 1, "video favorites")
    pre = request_ad(video, "slot_video_preroll", "DIGITAL")
    check(pre is not None, "video pre-roll ad")
    impression(video, pre)
    related_ad = request_ad(video, "slot_video_related", "FOOD")
    check(related_ad is None or related_ad["ad_id"] == "ad_food_coffee", "video related context ad")

    print("== 6. media revenue ==")
    na = Site(NEWS)
    na.json("/api/auth/admin-login", {"username": "newsadmin", "password": "123456"}, "POST")
    news_revenue = na.json("/api/admin/revenue")
    check("trend" in news_revenue and len(news_revenue["trend"]) == 7, "news revenue trend")
    va = Site(VIDEO)
    va.json("/api/auth/admin-login", {"username": "videoadmin", "password": "123456"}, "POST")
    video_stats = va.json("/api/admin/stats")
    check("trend" in video_stats or "impressions" in video_stats, "video admin statistics")

    print("== 7. word import and article lifecycle ==")
    try:
        from docx import Document
        doc = Document()
        doc.add_paragraph("Word 导入测试第一段。")
        doc.add_paragraph("Word 导入测试第二段。")
        docx_path = os.path.join(os.path.dirname(__file__), "_v3_import_test.docx")
        doc.save(docx_path)
        with open(docx_path, "rb") as handle:
            status, headers, body = multipart(na, "/api/admin/articles/import-word", "import.docx", handle.read())
        check(status == 200 and "Word 导入测试第一段" in json.loads(body).get("content", ""), "Word import parses docx")
        created = na.json("/api/admin/articles", {
            "title": "V3 联调临时文章",
            "summary": "用于验证草稿、发布和删除。",
            "content": json.loads(body)["content"],
            "content_category": "TECH",
            "push_home": False
        }, "POST")
        check(created["status"] == "DRAFT", "admin creates draft article")
        na.json("/api/admin/articles/" + created["article_id"] + "/publish", {}, "POST")
        update = na.request("/api/admin/articles/" + created["article_id"], data={
            "title": "不应成功", "summary": "x", "content": "x", "content_category": "TECH", "push_home": False
        }, method="PUT")
        check(update[0] == 409, "published article cannot be edited")
        na.json("/api/admin/articles/" + created["article_id"], method="DELETE")
        try:
            os.remove(docx_path)
        except OSError:
            pass
    except ImportError:
        print("SKIP Word import: python-docx not available")

    print("== 8. remember-me and login lockout ==")
    remember = Site(SHOP)
    login_user(remember, remember=True)
    for cookie in list(remember.jar):
        if cookie.name == "SHOP_SESSION":
            remember.jar.clear(cookie.domain, cookie.path, cookie.name)
    check(remember.json("/api/auth/me")["uid"] == "13800000000", "remember-me cookie restores login")

    lockout = Site(SHOP)
    phone = "13900000000"
    lockout.json("/api/auth/register", {"phone": phone, "password": "123456", "confirm_password": "123456", "nickname": "锁定测试"}, "POST")
    code = lockout.json("/api/auth/code", {"phone": phone}, "POST")["code"]
    for i in range(2):
        result = lockout.request("/api/auth/login", data={"phone": phone, "password": "wrong", "code": code, "remember": False}, method="POST")
        check(result[0] in (401, 400), "wrong password attempt " + str(i + 1))
    result = lockout.request("/api/auth/login", data={"phone": phone, "password": "wrong", "code": code, "remember": False}, method="POST")
    check(result[0] == 423 and json.loads(result[2]).get("code") == "PASSWORD_LOCKED", "third wrong password locks account")
    lockout.json("/api/auth/forgot", {"phone": phone, "password": "654321", "confirm_password": "654321"}, "POST")
    code = lockout.json("/api/auth/code", {"phone": phone}, "POST")["code"]
    check(login_user(lockout, phone, "654321")["username"] == "user2", "forgot password unlocks and auto username is user2")

    print("ALL V3 FLOW CHECKS PASSED")


if __name__ == "__main__":
    main()
