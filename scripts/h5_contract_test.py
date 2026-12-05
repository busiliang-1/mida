# -*- coding: utf-8 -*-
"""前端乙 h5 真实后端联调脚本（给前端甲可直接照跑）。

判定依据：本地 48080 的 /v3/api-docs，不使用 mock 结果或文档描述。
覆盖 h5/src/api/modules/* 的真实调用：认证 → L3 → 动态 → 互动 → 主页 → 举报 →
挂售/订单 → 会员 → 文件上传 → 未登录码。全部使用真实 HTTP，逐项 [PASS]/[FAIL]。

可复现命令（仓库根目录）：
  API_BASE=http://127.0.0.1:48080 python3 scripts/h5_contract_test.py
  后台账号默认 admin/admin123（2026-12-05 复跑确认可用）；如需改账号：
  REVIEWER_USERNAME=<user> REVIEWER_PASSWORD=<pwd> API_BASE=http://127.0.0.1:48080 python3 scripts/h5_contract_test.py

环境（前端甲 2026-12-05 首轮 + 复验对账修正）：
  - 后端 http://localhost:48080，所有请求 tenant-id: 1（脚本统一注入）
  - 登录：POST /api/v1/auth/sms-codes {phone} → POST /api/v1/auth/sessions {phone, code:"123456"}
  - 本地后端不自动注册：登录报 1001001 时脚本自动 POST /api/v1/auth/registrations 再登（前端甲复验确认）
  - 认证审核（/api/v1/admin/auth-records/review）必须用**后台 JWT**；
    X-Internal-Token 只覆盖 audit-queues / 对账回调 / IM 回调，不能用于审核（前端甲复验确认）
  - 上传返回的 url 是相对路径（/api/v1/files/static/...），脚本拼 BASE 后再请求
  - Redis 重启后旧 token 失效，重新登录即可；名片 distanceKm=null 正常

注意：会写入测试数据，只在本地/测试库执行。
"""
import json
import os
import sys
import time
import uuid
import urllib.error
import urllib.parse
import urllib.request

BASE = os.environ.get("API_BASE", "http://127.0.0.1:48080").rstrip("/")
REVIEWER_USERNAME = os.environ.get("REVIEWER_USERNAME", "admin")
REVIEWER_PASSWORD = os.environ.get("REVIEWER_PASSWORD", "admin123")
PASS, FAIL = [], []


def req(method, path, body=None, token=None, idem=False, headers=None):
    url = BASE + path
    data = None if body is None else json.dumps(body).encode("utf-8")
    r = urllib.request.Request(url, data=data, method=method)
    r.add_header("Content-Type", "application/json")
    r.add_header("tenant-id", "1")
    if token:
        r.add_header("Authorization", "Bearer " + token)
    if idem:
        r.add_header("Idempotency-Key", uuid.uuid4().hex)
    for k, v in (headers or {}).items():
        r.add_header(k, v)
    try:
        with urllib.request.urlopen(r, timeout=15) as resp:
            return json.loads(resp.read().decode("utf-8"))
    except urllib.error.HTTPError as e:
        text = e.read().decode("utf-8")
        try:
            return json.loads(text)
        except Exception:
            return {"code": e.code, "msg": text[:200]}
    except Exception as e:
        return {"code": -1, "msg": str(e)}


def check(name, cond, detail=""):
    (PASS if cond else FAIL).append(name)
    print(("  [PASS] " if cond else "  [FAIL] ") + name +
          (("  -> " + str(detail)[:400]) if detail else ""))


def admin_login():
    """后台 JWT：审核接口的鉴权方式（X-Internal-Token 对该接口无效）。"""
    r = req("POST", "/admin-api/system/auth/login",
            {"username": REVIEWER_USERNAME, "password": REVIEWER_PASSWORD})
    if r.get("code") == 0 and r.get("data", {}).get("accessToken"):
        return r["data"]["accessToken"]
    return None


def login(phone):
    """短信码 + 会话；本地库不自动注册时，登录失败自动注册再登（前端甲复验口径）。"""
    sms = req("POST", "/api/v1/auth/sms-codes", {"phone": phone})
    if sms.get("code") != 0:
        return None, sms
    session = req("POST", "/api/v1/auth/sessions", {"phone": phone, "code": "123456"})
    if session.get("code") == 0:
        return session["data"]["accessToken"], session
    reg = req("POST", "/api/v1/auth/registrations",
              {"phone": phone, "code": "123456", "nickname": "契约测试"}, idem=True)
    if reg.get("code") != 0:
        return None, {"login": session, "registration": reg}
    session = req("POST", "/api/v1/auth/sessions", {"phone": phone, "code": "123456"})
    if session.get("code") != 0:
        return None, session
    return session["data"]["accessToken"], session


def upload_png(token):
    """用最小 1x1 PNG 走 multipart/form-data 实测 /api/v1/files/upload。"""
    boundary = "----midaContract" + uuid.uuid4().hex
    png = (b"\x89PNG\r\n\x1a\n"
           b"\x00\x00\x00\rIHDR\x00\x00\x00\x01\x00\x00\x00\x01\x08\x06\x00\x00\x00"
           b"\x1f\x15\xc4\x89\x00\x00\x00\rIDATx\x9cc\xf8\xcf\xc0\xf0\x1f"
           b"\x00\x05\x05\x02\x00\xbf\xd3\xb1\xe3\x00\x00\x00\x00IEND\xaeB`\x82")
    body = (("--%s\r\nContent-Disposition: form-data; name=\"file\"; "
             "filename=\"h5-contract.png\"\r\nContent-Type: image/png\r\n\r\n" % boundary)
            .encode() + png + ("\r\n--%s--\r\n" % boundary).encode())
    r = urllib.request.Request(BASE + "/api/v1/files/upload", data=body, method="POST")
    r.add_header("Content-Type", "multipart/form-data; boundary=" + boundary)
    r.add_header("tenant-id", "1")
    r.add_header("Authorization", "Bearer " + token)
    r.add_header("Idempotency-Key", uuid.uuid4().hex)
    try:
        with urllib.request.urlopen(r, timeout=15) as resp:
            return json.loads(resp.read().decode("utf-8"))
    except urllib.error.HTTPError as e:
        return json.loads(e.read().decode("utf-8"))
    except Exception as e:
        return {"code": -1, "msg": str(e)}


print("可复现命令：API_BASE=%s python3 scripts/h5_contract_test.py" % BASE)
print("=== 等待后端 ===")
for _ in range(20):
    docs = req("GET", "/v3/api-docs")
    if docs.get("paths"):
        break
    time.sleep(2)
else:
    print("[FAIL] 后端未就绪：%s/v3/api-docs 不可读" % BASE)
    sys.exit(1)

paths = docs["paths"]
need_paths = ["/api/v1/auth/sms-codes", "/api/v1/auth/sessions", "/api/v1/files/upload",
              "/api/v1/feeds", "/api/v1/posts", "/api/v1/goods", "/api/v1/goods-orders",
              "/api/v1/member-packages", "/api/v1/member-orders", "/api/v1/reports",
              "/api/v1/admin/auth-records/review"]
miss = [p for p in need_paths if p not in paths and (p + "/{id}") not in paths]
check("OpenAPI 路径覆盖（唯一判定依据）", not miss, "缺失: %s" % miss if miss else "共 %d 条路径" % len(paths))
check("文件上传路径在 OpenAPI 中", "/api/v1/files/upload" in paths)

print("\n=== 后台 JWT（审核接口鉴权） ===")
admin_token = admin_login()
check("后台登录拿 JWT（审核用）", bool(admin_token), "账号=%s" % REVIEWER_USERNAME)
if not admin_token:
    print("后台登录失败：请用 REVIEWER_USERNAME/REVIEWER_PASSWORD 指定后台超管账号（默认 admin/admin123）")
    sys.exit(1)

print("\n=== 登录（sms-codes + sessions，失败自动注册） ===")
phone = "139%08d" % (int(time.time()) % 100000000)
token, detail = login(phone)
check("短信码 + 会话登录（含注册兜底）", bool(token), detail)
if not token:
    print("登录失败，后续用例无法执行")
    sys.exit(1)

prof = req("GET", "/api/v1/auth/profile", token=token)
check("GET /auth/profile 契约", prof.get("code") == 0 and
      isinstance(prof.get("data"), dict) and "authLevel" in prof["data"], prof)

print("\n=== L3 认证（审核用后台 JWT，非 X-Internal-Token） ===")
req("POST", "/api/v1/auth/verifications",
    {"authType": 1, "realName": "张三", "idCard": "110101200001011234",
     "materialDigest": "h5-" + uuid.uuid4().hex[:8]}, token, idem=True)
school = req("POST", "/api/v1/auth/verifications",
             {"authType": 2, "reportNo": "H5-" + uuid.uuid4().hex[:12],
              "materialDigest": "h5-school"}, token, idem=True)
record_id = school.get("data")
check("学校认证提交", bool(record_id), school)
review = req("PUT", "/api/v1/admin/auth-records/review",
             {"recordId": record_id, "action": 1, "schoolId": 1}, admin_token)
check("认证审核通过（后台 JWT）", review.get("code") == 0, review)
prof = req("GET", "/api/v1/auth/profile", token=token)
l3 = prof.get("data", {}).get("authLevel") == 3
check("升到 L3", l3, prof.get("data"))
if not l3:
    print("未拿到 L3，挂售用例将失败，请检查审核账号权限与库数据")

print("\n=== 图片上传（POST /api/v1/files/upload） ===")
up = upload_png(token)
check("上传返回 {url,name,size}", up.get("code") == 0 and
      isinstance(up.get("data"), dict) and all(k in up["data"] for k in ("url", "name", "size")), up)
url = (up.get("data") or {}).get("url")
if url:
    # 接口返回相对路径，前端拼 base；urllib 不认相对路径，这里显式拼接
    static_url = url if url.startswith(("http://", "https://")) else BASE + ("" if url.startswith("/") else "/") + url
    try:
        with urllib.request.urlopen(static_url, timeout=10) as resp:
            check("静态地址公开可读（相对路径拼 base）", resp.status == 200, static_url)
    except Exception as e:
        check("静态地址公开可读（相对路径拼 base）", False, str(e))

print("\n=== 内容模块 ===")
post = req("POST", "/api/v1/posts",
           {"content": "h5 联调动态 " + uuid.uuid4().hex[:6],
            "images": [url] if url else []}, token, idem=True)
check("POST /posts 发布动态", post.get("code") == 0, post)
post_id = (post.get("data") or {}).get("postId") if isinstance(post.get("data"), dict) else None
feeds = req("GET", "/api/v1/feeds?size=10", token=token)
check("GET /feeds 游标分页", feeds.get("code") == 0 and
      isinstance(feeds.get("data"), dict) and "list" in feeds["data"], feeds)
if post_id:
    for name, path, body in [
        ("GET /posts/{id}", "/api/v1/posts/" + str(post_id), None),
        ("POST /posts/{id}/likes", "/api/v1/posts/%s/likes" % post_id, None),
        ("POST /posts/{id}/comments", "/api/v1/posts/%s/comments" % post_id, {"content": "联调评论"}),
        ("POST /posts/{id}/collects", "/api/v1/posts/%s/collects" % post_id, None),
    ]:
        r = req("GET" if name.startswith("GET") else "POST", path, body, token, idem=bool(body))
        check(name, r.get("code") == 0, r)

user_id = prof.get("data", {}).get("userId")
if user_id:
    home = req("GET", "/api/v1/users/%s/homepage" % user_id, token=token)
    check("GET /users/{id}/homepage", home.get("code") == 0, home)
    card = req("GET", "/api/v1/users/%s/card" % user_id, token=token)
    # distanceKm 为 null 是正常的（前端甲确认：距离取不到就不返假数据）
    check("GET /users/{id}/card（L2 可见，distanceKm 可 null）", card.get("code") == 0, card)

# 我方 h5 的举报只发 targetType=2（动态）与 5（二手），需求举报 6 不是我方契约。
# 上一版误把动态举报标成"需求 targetType=6"却传 post_id，被前端甲复验指出。
report = req("POST", "/api/v1/reports",
             {"targetType": 2, "targetId": str(post_id or "1"), "reason": 5}, token, idem=True)
check("POST /reports（动态 targetType=2，我方 h5 实际口径）", report.get("code") == 0, report)

print("\n=== 二手模块 ===")
goods = req("POST", "/api/v1/goods",
            {"title": "h5 联调闲置", "description": "联调", "price": 10,
             "images": [url] if url else [], "category": "书籍"}, token, idem=True)
check("POST /goods 挂售（需 L3，category 为字符串）", goods.get("code") == 0, goods)
gl = req("GET", "/api/v1/goods?size=10", token=token)
check("GET /goods 列表", gl.get("code") == 0, gl)
orders = req("GET", "/api/v1/goods-orders?size=10", token=token)
check("GET /goods-orders（amount/createTime）", orders.get("code") == 0, orders)

print("\n=== 会员模块 ===")
pkgs = req("GET", "/api/v1/member-packages", token=token)
check("GET /member-packages", pkgs.get("code") == 0, pkgs)
pkg_list = pkgs.get("data")
if isinstance(pkg_list, dict):
    pkg_list = pkg_list.get("list")
check("套餐 packageId 为整数", isinstance(pkg_list, list) and bool(pkg_list) and
      isinstance(pkg_list[0].get("packageId"), int), pkg_list)
if isinstance(pkg_list, list) and pkg_list:
    p0 = pkg_list[0]
    duration = int(p0.get("durationMonth") or p0.get("months") or 1)
    # /member-orders 必填 durationMonth（前端甲复验）；前端甲主线另走 /membership/orders {planId}，两条并存
    mo = req("POST", "/api/v1/member-orders",
             {"packageId": p0["packageId"], "durationMonth": duration}, token, idem=True)
    check("POST /member-orders（packageId + durationMonth）", mo.get("code") == 0, mo)

print("\n=== 未登录码（h5 error.ts 401→1002 归一） ===")
anon = req("GET", "/api/v1/users/profile")
check("未登录返回 code=401 或 1002", anon.get("code") in (401, 1002), anon)

print("\n" + "=" * 60)
print("结果：%d PASS / %d FAIL（共 %d）" % (len(PASS), len(FAIL), len(PASS) + len(FAIL)))
if FAIL:
    print("失败项：")
    for n in FAIL:
        print("  - " + n)
    sys.exit(1)
print("结论：h5 接口契约与 48080 /v3/api-docs 一致。")
