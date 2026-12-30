import json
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


def login_c_user(op):
    status, final, body = get(op, BASE + "/shop/")
    qs = urllib.parse.parse_qs(urllib.parse.urlparse(final).query)
    data = json.loads(post_json(op, BASE + "/passport/api/login", {
        "username": "demo", "password": "123456",
        "client": qs.get("client", ["shop"])[0], "state": qs.get("state", [""])[0]
    })[2])
    get(op, data["redirectUrl"])


def main():
    user, _ = opener()
    login_c_user(user)
    get(user, BASE + "/news/")
    status, final, body = get(user, BASE + "/news/api/ad?slotId=slot_news_home_top")
    ad_data = json.loads(body)
    print("ad", status, ad_data)
    request_id = ad_data["ad"]["request_id"]
    ad_id = ad_data["ad"]["ad_id"]
    status, final, body = post_json(user, BASE + "/news/api/ad/impression", {"request_id": request_id, "ad_id": ad_id})
    print("impression", status, body)
    status, final, body = get(user, BASE + "/news/api/ad/click?requestId=" + urllib.parse.quote(request_id))
    print("click-final-url", final)
    print("click-page-title", "简购商城" in body)

    admin, _ = opener()
    status, final, body = post_json(admin, BASE + "/ad/api/admin/login", {"username": "admin", "password": "123456"})
    print("admin-login", status, body)
    status, final, body = get(admin, BASE + "/ad/api/admin/system/stats")
    print("platform-stats", body)
    status, final, body = get(admin, BASE + "/ad/api/admin/system/ads?status=APPROVED")
    print("admin-approved-ads", status, len(json.loads(body)))

    adv, _ = opener()
    status, final, body = post_json(adv, BASE + "/ad/api/admin/login", {"username": "advertiser", "password": "123456"})
    print("advertiser-login", status, body)
    status, final, body = post_json(adv, BASE + "/ad/api/admin/advertiser/ads?submit=true", {
        "ad_name": "自动化联调测试广告",
        "title": "测试投放：运动鞋",
        "description": "用于验证广告平台创建、审核、匹配、计费流程的测试广告。",
        "image_url": BASE + "/ad/assets/ad-default.svg",
        "landing_url": BASE + "/shop/product.html?id=p_sports_shoes",
        "target_category_code": "SPORTS",
        "billing_mode": "CPC",
        "bid": 1.2,
        "budget_total": 500,
        "budget_daily": 100,
        "start_time": "2026-12-01 00:00:00",
        "end_time": "2027-12-31 23:59:59"
    })
    print("create-ad", status, body[:500])
    created = json.loads(body)
    ad_id_created = created["ad_id"]
    status, final, body = get(admin, BASE + "/ad/api/admin/system/ads?status=PENDING")
    print("pending-ads", len(json.loads(body)))
    status, final, body = post_json(admin, BASE + f"/ad/api/admin/system/ads/{ad_id_created}/review", {"action": "APPROVE"})
    print("review", status, body)
    status, final, body = get(adv, BASE + "/ad/api/admin/advertiser/ads")
    mine = json.loads(body)
    print("advertiser-ads", len(mine))
    status, final, body = get(adv, BASE + "/ad/api/admin/advertiser/stats")
    print("advertiser-stats", body)

    pub, _ = opener()
    status, final, body = post_json(pub, BASE + "/ad/api/admin/login", {"username": "news_pub", "password": "123456"})
    print("publisher-login", status, body)
    status, final, body = get(pub, BASE + "/ad/api/admin/publisher/stats")
    print("publisher-stats", body[:500])
    status, final, body = get(pub, BASE + "/ad/api/admin/publisher/settlements")
    print("publisher-settlements", body)


if __name__ == "__main__":
    main()
