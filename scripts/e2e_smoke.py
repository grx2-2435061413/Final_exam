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
    with op.open(url, timeout=15) as r:
        body = r.read().decode("utf-8", "replace")
        return r.status, r.geturl(), body


def post_json(op, url, payload):
    data = json.dumps(payload).encode("utf-8")
    req = urllib.request.Request(url, data=data, headers={"Content-Type": "application/json"})
    with op.open(req, timeout=15) as r:
        body = r.read().decode("utf-8", "replace")
        return r.status, r.geturl(), body


def main():
    op, jar = opener()
    status, final, body = get(op, BASE + "/shop/")
    print("shop-first", status, final, len(body))
    parsed = urllib.parse.urlparse(final)
    qs = urllib.parse.parse_qs(parsed.query)
    client = qs.get("client", ["shop"])[0]
    state = qs.get("state", [""])[0]
    print("client/state", client, state)
    status, final, body = post_json(op, BASE + "/passport/api/login", {
        "username": "demo", "password": "123456", "client": client, "state": state
    })
    print("passport-login", status, final, body[:200])
    login_data = json.loads(body)
    redirect_url = login_data["redirectUrl"]
    status, final, body = get(op, redirect_url)
    print("shop-after-login", status, final, len(body), body[:80].replace("\n", " "))
    status, final, body = get(op, BASE + "/shop/api/me")
    print("shop-me", status, body)
    status, final, body = get(op, BASE + "/shop/api/products")
    print("shop-products", status, len(json.loads(body)))
    status, final, body = get(op, BASE + "/shop/api/products/p_sports_shoes")
    print("shop-view-product", status, json.loads(body).get("name"))
    status, final, body = get(op, BASE + "/news/")
    print("news-auto-sso", status, final, len(body), body[:80].replace("\n", " "))
    status, final, body = get(op, BASE + "/news/api/ad?slotId=slot_news_home_top")
    print("news-ad", status, body[:500])
    status, final, body = get(op, BASE + "/video/")
    print("video-auto-sso", status, final, len(body), body[:80].replace("\n", " "))
    print("cookies", [(c.name, c.domain, c.path) for c in jar])


if __name__ == "__main__":
    main()
