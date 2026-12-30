import json
import sys
import urllib.parse
import urllib.request
from http.cookiejar import CookieJar

BASE = "http://localhost:18080"


def opener():
    jar = CookieJar()
    return urllib.request.build_opener(urllib.request.HTTPCookieProcessor(jar)), jar


def get(op, url):
    with op.open(url, timeout=20) as r:
        return r.status, r.geturl(), r.read().decode("utf-8", "replace")


def post_json(op, url, payload=None):
    data = json.dumps(payload or {}).encode("utf-8")
    req = urllib.request.Request(url, data=data, headers={"Content-Type": "application/json"})
    with op.open(req, timeout=20) as r:
        return r.status, r.geturl(), r.read().decode("utf-8", "replace")


def login_user(op):
    status, final, body = get(op, BASE + "/shop/")
    qs = urllib.parse.parse_qs(urllib.parse.urlparse(final).query)
    data = json.loads(post_json(op, BASE + "/passport/api/login", {
        "username": "demo", "password": "123456",
        "client": qs.get("client", ["shop"])[0], "state": qs.get("state", [""])[0]
    })[2])
    get(op, data["redirectUrl"])


def main():
    user, jar = opener()
    login_user(user)
    # Order flow
    status, final, body = post_json(user, BASE + "/shop/api/orders", {
        "product_id": "p_sports_shoes", "quantity": 1,
        "receiver_name": "测试收货人", "receiver_phone": "13800000000", "receiver_address": "测试地址 1 号"
    })
    print("order", status, body[:300])
    order_id = json.loads(body).get("order_id")
    print("order-id-length", len(order_id) if order_id else None)
    status, final, body = get(user, BASE + "/shop/api/orders")
    print("orders", len(json.loads(body)))

    # News and video pages + ad click
    get(user, BASE + "/news/")
    status, final, body = get(user, BASE + "/news/api/ad?slotId=slot_news_home_top")
    ad = json.loads(body).get("ad")
    print("news-ad", ad.get("ad_id") if ad else None)
    if ad:
        post_json(user, BASE + "/news/api/ad/impression", {"request_id": ad["request_id"], "ad_id": ad["ad_id"]})
        status, final, body = get(user, BASE + "/news/api/ad/click?requestId=" + urllib.parse.quote(ad["request_id"]))
        print("click-final", final)
    get(user, BASE + "/video/")
    status, final, body = get(user, BASE + "/video/api/ad?slotId=slot_video_home_feed")
    print("video-ad", status, body[:300])
    status, final, body = get(user, BASE + "/video/api/videos")
    print("videos", len(json.loads(body)))

    # News local admin
    nadmin, _ = opener()
    print("news-admin-login", post_json(nadmin, BASE + "/news/api/admin/login", {"username": "newsadmin", "password": "123456"})[2])
    print("news-admin-articles", len(json.loads(get(nadmin, BASE + "/news/api/admin/articles")[2])))
    print("news-admin-slots", len(json.loads(get(nadmin, BASE + "/news/api/admin/slots")[2])))

    # AdHub admin settlement for today
    admin, _ = opener()
    post_json(admin, BASE + "/ad/api/admin/login", {"username": "admin", "password": "123456"})
    status, final, body = get(admin, BASE + "/ad/api/admin/system/stats")
    print("stats-after", body)
    status, final, body = post_json(admin, BASE + "/ad/api/admin/system/settlements/generate", {"date": "2026-12-29"})
    print("settlement-generate", status, body[:600])
    status, final, body = get(admin, BASE + "/ad/api/admin/system/settlements")
    print("settlements", body[:600])
    status, final, body = get(admin, BASE + "/ad/api/admin/system/interests?uid=u_4c1c0bef48e34099899d2649b9000fe4")
    print("interests", body[:400])

    # Publisher stats and settlements
    pub, _ = opener()
    post_json(pub, BASE + "/ad/api/admin/login", {"username": "news_pub", "password": "123456"})
    status, final, body = get(pub, BASE + "/ad/api/admin/publisher/stats")
    print("publisher-stats", body[:400])
    status, final, body = get(pub, BASE + "/ad/api/admin/publisher/settlements")
    print("publisher-settlements", body[:400])


if __name__ == "__main__":
    main()
