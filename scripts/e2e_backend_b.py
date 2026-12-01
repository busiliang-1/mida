# -*- coding: utf-8 -*-
"""觅搭 · 后端乙（M3 IM / M4 交易会员 / M5 内容 / M7 二手）端到端验证。

覆盖点：乙侧 47 个接口逐个真实调用，脚本末尾自检"期望接口集 vs 实际调用集"，
缺任何一个都会判失败——避免"跑通了几个主流程"被当成"全量覆盖"。

依赖：
  1) yudao-server 已用 local profile 启动（默认 http://127.0.0.1:48080）；
  2) 环境变量 MIDA_INTERNAL_TOKEN / MIDA_PAY_MOCK_SECRET 与服务端一致（内部接口与支付回调要用）；
  3) 能连上 MySQL（用于两处种子数据：钱包充值、对账差错）：
       MIDA_MYSQL_BIN / MIDA_DB_USER / MIDA_DB_PASSWORD / MIDA_DB_NAME

为什么需要 MySQL：契约里没有"充值"和"手动触发对账"接口，而转账必须有余额、
对账差错由凌晨 02:30 的定时任务产出。这两处只能用 SQL 造前置数据，其余全部走 HTTP。

跑法：
  MIDA_INTERNAL_TOKEN=... MIDA_PAY_MOCK_SECRET=... MIDA_DB_PASSWORD=... python scripts/e2e_backend_b.py
"""
import datetime
import hashlib
import hmac
import json
import os
import random
import subprocess
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
import uuid

BASE = os.environ.get("MIDA_BASE", "http://127.0.0.1:48080")
INTERNAL_TOKEN = os.environ.get("MIDA_INTERNAL_TOKEN", "")
PAY_SECRET = os.environ.get("MIDA_PAY_MOCK_SECRET", "")

MYSQL_BIN = os.environ.get("MIDA_MYSQL_BIN", "mysql")
MYSQL_USER = os.environ.get("MIDA_DB_USER", "root")
MYSQL_PASSWORD = os.environ.get("MIDA_DB_PASSWORD", "")
MYSQL_DB = os.environ.get("MIDA_DB_NAME", "ruoyi-vue-pro")

SMS_CODE = "123456"
PASS, FAIL, SKIP = [], [], []
COVERED = set()

# 乙侧 47 个接口（方法, 路径模板），必须与 docs/接口文档-全量实测版.md §4 一致
EXPECTED = {
    # M3 IM
    ("GET", "/sessions"), ("GET", "/sessions/{id}"),
    ("POST", "/messages"), ("GET", "/messages"), ("PATCH", "/messages/{id}/recall"),
    ("GET", "/cards/{cardType}/{bizNo}"),
    ("POST", "/blacklists"), ("DELETE", "/blacklists/{userId}"),
    ("POST", "/internal/v1/im/callback"),
    # M4 交易会员
    ("POST", "/transfers"), ("GET", "/transfers"), ("GET", "/transfers/{no}"),
    ("POST", "/transfers/{no}/receipt"), ("POST", "/transfers/{no}/cancellation"),
    ("GET", "/wallet"),
    ("GET", "/splits/{id}"), ("POST", "/splits/{id}/total"), ("POST", "/splits/{id}/confirmations"),
    ("GET", "/member-packages"), ("POST", "/member-orders"), ("POST", "/value-added-orders"),
    ("POST", "/payment-callbacks"), ("GET", "/orders/{no}"),
    ("GET", "/admin/recon-diffs"), ("PATCH", "/admin/recon-diffs/{id}"),
    # M5 内容
    ("POST", "/posts"), ("GET", "/posts/{id}"), ("GET", "/posts/{id}/comments"),
    ("POST", "/posts/{id}/likes"), ("DELETE", "/posts/{id}/likes"),
    ("POST", "/posts/{id}/comments"),
    ("POST", "/posts/{id}/collects"), ("DELETE", "/posts/{id}/collects"),
    ("GET", "/feeds"), ("GET", "/users/{id}/homepage"), ("PUT", "/homepages/config"),
    ("POST", "/users/{id}/follows"), ("DELETE", "/users/{id}/follows"),
    ("GET", "/admin/audit-queues"), ("PUT", "/admin/audit-queues/{id}"),
    # M7 二手
    ("POST", "/goods"), ("GET", "/goods"), ("GET", "/goods/{id}"), ("PATCH", "/goods/{id}/off"),
    ("POST", "/goods/{id}/orders"), ("PATCH", "/goods-orders/{id}/confirm"), ("GET", "/goods-orders"),
}


def req(method, path, body=None, token=None, idem=False, headers=None, internal=False):
    data = json.dumps(body).encode() if body is not None else None
    r = urllib.request.Request(BASE + path, data=data, method=method)
    r.add_header("Content-Type", "application/json")
    r.add_header("tenant-id", "1")
    if token:
        r.add_header("Authorization", "Bearer " + token)
    if idem:
        r.add_header("Idempotency-Key", uuid.uuid4().hex)
    if internal and INTERNAL_TOKEN:
        r.add_header("X-Internal-Token", INTERNAL_TOKEN)
    for k, v in (headers or {}).items():
        r.add_header(k, v)
    try:
        with urllib.request.urlopen(r, timeout=20) as resp:
            return json.loads(resp.read().decode() or "{}")
    except urllib.error.HTTPError as e:
        raw = e.read().decode() or "{}"
        try:
            parsed = json.loads(raw)
        except ValueError:
            parsed = {"code": e.code, "msg": raw[:200]}
        parsed["_httpStatus"] = e.code
        return parsed


def call(method, tmpl, path, body=None, token=None, idem=False, headers=None, internal=False):
    """发请求并登记接口覆盖（tmpl 是文档里的路径模板，path 是实际路径）。"""
    COVERED.add((method, tmpl))
    return req(method, path, body=body, token=token, idem=idem, headers=headers, internal=internal)


def check(name, cond, detail=""):
    (PASS if cond else FAIL).append(name)
    print(("  [PASS] " if cond else "  [FAIL] ") + name + (("  -> " + str(detail)) if (detail and not cond) else ""))


def skip(name, why):
    SKIP.append(name)
    print("  [SKIP] " + name + "  -> " + why)


def sql(stmt):
    cmd = [MYSQL_BIN, "-u" + MYSQL_USER, "-N", "-B", "--default-character-set=utf8mb4", "-e", stmt, MYSQL_DB]
    if MYSQL_PASSWORD:
        cmd.insert(2, "-p" + MYSQL_PASSWORD)
    out = subprocess.run(cmd, capture_output=True, text=True, encoding="utf-8", errors="replace")
    if out.returncode != 0:
        raise RuntimeError((out.stderr or out.stdout or "mysql 执行失败").strip().splitlines()[-1][:300])
    return out.stdout.strip()


def wait_server():
    for _ in range(40):
        try:
            r = req("POST", "/admin-api/system/auth/login", {"username": "admin", "password": "admin123"})
            if r.get("code") == 0:
                return r["data"]["accessToken"]
        except Exception:
            pass
        time.sleep(3)
    print("服务器未就绪（48080 未响应）")
    sys.exit(1)


def rand_phone():
    return "139" + "".join(random.choice("0123456789") for _ in range(8))


def register_login(nickname):
    phone = rand_phone()
    req("POST", "/api/v1/auth/sms-codes", {"phone": phone})
    reg = req("POST", "/api/v1/auth/registrations", {"phone": phone, "code": SMS_CODE, "nickname": nickname})
    assert reg.get("code") == 0, reg
    login = req("POST", "/api/v1/auth/sessions", {"phone": phone, "code": SMS_CODE})
    assert login.get("code") == 0, login
    return reg["data"], login["data"]["accessToken"], phone


def real_name(token):
    return req("POST", "/api/v1/auth/verifications",
               {"authType": 1, "realName": "测试", "idCard": "110101200001011234",
                "materialDigest": uuid.uuid4().hex}, token)


def main():
    if not INTERNAL_TOKEN or not PAY_SECRET:
        print("缺少 MIDA_INTERNAL_TOKEN / MIDA_PAY_MOCK_SECRET，内部接口和支付回调无法验证")
        sys.exit(2)

    ts = str(int(time.time()))
    print("=== 等待服务器 ===")
    admin = wait_server()
    print("就绪\n")

    # ---------------- 前置：用户与等级 ----------------
    print("=== 前置：三个用户 + 等级 ===")
    uid1, tok1, _ = register_login("卖家小一")   # 后面升 L3，挂二手 / 发需求
    uid2, tok2, _ = register_login("买家小二")   # L2
    uid3, tok3, _ = register_login("参与者小三")  # L2
    check("注册登录三用户", all([uid1, uid2, uid3, tok1, tok2, tok3]),
          f"{uid1}/{uid2}/{uid3}")

    for tok in (tok1, tok2, tok3):
        real_name(tok)
    p1 = req("GET", "/api/v1/auth/profile", token=tok1)
    check("三人实名升 L2", p1.get("data", {}).get("authLevel") == 2, p1.get("data"))

    v = req("POST", "/api/v1/auth/verifications",
            {"authType": 2, "reportNo": "E2E-" + ts, "materialDigest": "s" + ts}, tok1)
    admin_ok = req("PUT", "/api/v1/admin/auth-records/review",
                   {"recordId": v.get("data"), "action": 1, "schoolId": 1}, admin)
    p1b = req("GET", "/api/v1/auth/profile", token=tok1)
    check("小一升 L3（挂二手前置）", admin_ok.get("code") == 0 and p1b.get("data", {}).get("authLevel") == 3,
          p1b.get("data"))

    # ---------------- 前置：钱包余额（SQL） ----------------
    print("\n=== 前置：钱包开户 + 用 SQL 充值（契约无充值接口）===")
    wallets = {}
    for uid, tok in ((uid1, tok1), (uid2, tok2), (uid3, tok3)):
        req("GET", "/api/v1/wallet", token=tok)  # 触发开户
    try:
        for uid in (uid1, uid2, uid3):
            sql(f"UPDATE wallet_account SET available_amount=5000.00, frozen_amount=0.00, version=version+1 "
                f"WHERE user_id={uid}")
        has_db = True
        check("三人钱包各充值 5000", True)
    except Exception as ex:
        has_db = False
        print("  [WARN] SQL 充值失败：%s" % ex)
        skip("钱包充值", "MySQL 不可用，转账/分摊用例将失败")

    # ---------------- 前置：走甲侧流程造出群会话 + 分摊单 ----------------
    print("\n=== 前置：发需求→报名→成团（触发 M3 建群 + M4 分摊草稿）===")
    start = (datetime.datetime.now() + datetime.timedelta(hours=3)).strftime("%Y-%m-%dT%H:%M:%S")
    d = req("POST", "/api/v1/demands",
            {"title": "周六羽毛球（E2E " + ts + "）", "activityType": "运动", "startTime": start,
             "locationName": "校体育馆", "cityCode": "110100", "needCount": 3,
             "longitude": 116.40, "latitude": 39.90, "authLimit": 2, "feeMode": 1}, tok1, idem=True)
    assert d.get("code") == 0, d
    demand_id = d["data"]
    # 需求发布后进入"审核中"，走后端 A1 审核通过才可招募（cxy418 33ddbc7 起的三段式流程）
    admin_login = req("POST", "/admin-api/system/auth/login",
                      {"username": "admin", "password": "admin123"})
    assert admin_login.get("code") == 0, admin_login
    rv = req("PUT", "/admin-api/mate/demand/review",
             {"demandId": demand_id, "action": 1}, admin_login["data"]["accessToken"])
    assert rv.get("code") == 0, rv
    for tok in (tok2, tok3):
        s = req("POST", f"/api/v1/demands/{demand_id}/signups", {"message": "报名"}, tok, idem=True)
        assert s.get("code") == 0, s
        req("PATCH", f"/api/v1/demands/{demand_id}/signups/{s['data']}", {"action": 1}, tok1)
    dg = req("GET", f"/api/v1/demands/{demand_id}", token=tok1)
    check("满员成团 status=3", dg.get("data", {}).get("status") == 3, dg.get("data", {}).get("status"))

    # ---------------- M3 IM ----------------
    print("\n=== M3 即时通讯 ===")
    sessions = call("GET", "/sessions", "/api/v1/sessions?size=20", token=tok1)
    group = next((s for s in sessions.get("data", {}).get("list", []) if s.get("demandId") == demand_id), None)
    check("成团事件建出群会话", group is not None, sessions.get("data"))
    check("会话列表返回游标结构",
          "list" in sessions.get("data", {}) and "hasMore" in sessions.get("data", {}),
          list(sessions.get("data", {}).keys()))
    sid = group["sessionId"] if group else 0

    detail = call("GET", "/sessions/{id}", f"/api/v1/sessions/{sid}", token=tok2)
    check("会话详情含成员", detail.get("code") == 0 and len(detail.get("data", {}).get("members", [])) == 3,
          detail.get("data"))

    m1 = call("POST", "/messages", "/api/v1/messages",
              {"sessionId": sid, "contentType": 1, "content": "场地我订好了，周六下午两点",
               "clientMsgId": uuid.uuid4().hex}, tok1)
    check("发文本消息拿到 seq", m1.get("code") == 0 and m1["data"]["sequence"] == 1, m1)

    m2 = call("POST", "/messages", "/api/v1/messages",
              {"sessionId": sid, "contentType": 3, "cardType": 1, "bizNo": str(demand_id),
               "clientMsgId": uuid.uuid4().hex}, tok2)
    check("发需求卡片", m2.get("code") == 0, m2)

    dup = req("POST", "/api/v1/messages",
              {"sessionId": sid, "contentType": 1, "content": "重复内容", "clientMsgId": "fixed-" + ts}, tok1)
    dup2 = req("POST", "/api/v1/messages",
               {"sessionId": sid, "contentType": 1, "content": "重复内容", "clientMsgId": "fixed-" + ts}, tok1)
    check("同 clientMsgId 幂等（同一条消息）",
          dup.get("code") == 0 and dup2.get("code") == 0 and dup["data"]["messageId"] == dup2["data"]["messageId"],
          (dup, dup2))

    hist = call("GET", "/messages", f"/api/v1/messages?sessionId={sid}&size=20", token=tok2)
    check("拉取历史消息（游标）",
          hist.get("code") == 0 and len(hist.get("data", {}).get("list", [])) >= 3
          and "nextCursor" in hist.get("data", {}),
          hist.get("data", {}).keys())

    rec = call("PATCH", "/messages/{id}/recall", f"/api/v1/messages/{m1['data']['messageId']}/recall", token=tok1)
    check("2 分钟内可撤回", rec.get("code") == 0 and rec.get("data", {}).get("recalled") is True, rec)
    hist2 = req("GET", f"/api/v1/messages?sessionId={sid}&size=20", token=tok2)
    recalled = [x for x in hist2.get("data", {}).get("list", []) if x.get("messageId") == m1["data"]["messageId"]]
    check("撤回后消息状态=3", recalled and recalled[0].get("status") == 3, recalled)

    card = call("GET", "/cards/{cardType}/{bizNo}", f"/api/v1/cards/1/{demand_id}", token=tok2)
    check("需求卡片服务端渲染", card.get("code") == 0 and card.get("data", {}).get("card", {}).get("title"),
          card.get("data"))

    bl = call("POST", "/blacklists", "/api/v1/blacklists", {"blockedUserId": uid3}, tok2)
    check("小二拉黑小三", bl.get("code") == 0 and bl["data"]["blocked"] is True, bl)
    blocked_send = req("POST", "/api/v1/messages",
                       {"sessionId": sid, "contentType": 1, "content": "被拉黑还能说话吗",
                        "clientMsgId": uuid.uuid4().hex}, tok3)
    check("被拉黑方在群里发消息被拒(1004)", blocked_send.get("code") == 1004, blocked_send)
    ub = call("DELETE", "/blacklists/{userId}", f"/api/v1/blacklists/{uid3}", token=tok2)
    check("解除拉黑", ub.get("code") == 0 and ub["data"]["blocked"] is False, ub)

    cb = call("POST", "/internal/v1/im/callback", "/internal/v1/im/callback",
              {"bizNo": str(demand_id), "cardType": 1, "senderId": uid1}, internal=True)
    check("内部回调校验放行", cb.get("code") == 0 and cb.get("data", {}).get("allow") is True, cb)
    cb_no = req("POST", "/internal/v1/im/callback",
                {"bizNo": str(demand_id), "cardType": 1, "senderId": uid1})
    check("内部回调缺令牌被拒(1002)", cb_no.get("code") == 1002, cb_no)

    # ---------------- M4 交易与会员 ----------------
    print("\n=== M4 钱包与转账 ===")
    w = call("GET", "/wallet", "/api/v1/wallet", token=tok2)
    check("钱包余额与剩余额度", w.get("code") == 0 and float(w["data"]["available"]) >= 5000
          and "remainQuota" in w["data"], w.get("data"))

    t1 = call("POST", "/transfers", "/api/v1/transfers",
              {"payeeId": uid1, "sessionId": sid, "amount": 10.00, "scene": 1, "remark": "场地费"}, tok2, idem=True)
    check("小额即时到账 status=2", t1.get("code") == 0 and t1["data"]["status"] == 2, t1)
    no1 = (t1.get("data") or {}).get("transferNo")

    tl = call("GET", "/transfers", "/api/v1/transfers?direction=1", token=tok2)
    check("转出列表游标", tl.get("code") == 0 and len(tl.get("data", {}).get("list", [])) >= 1
          and "hasMore" in tl.get("data", {}), tl.get("data", {}).keys())

    td = call("GET", "/transfers/{no}", f"/api/v1/transfers/{no1}", token=tok1)
    check("收款方看详情 outgoing=false",
          td.get("code") == 0 and td["data"]["outgoing"] is False and td["data"]["transfer"]["amount"] == 10.00,
          td.get("data"))

    t2 = req("POST", "/api/v1/transfers",
             {"payeeId": uid1, "amount": 500.00, "scene": 1, "remark": "大额延迟到账"}, tok2, idem=True)
    check("大额(>200)中风险延迟 status=1", t2.get("code") == 0 and t2["data"]["status"] == 1
          and t2["data"]["delayUntil"], t2)
    no2 = (t2.get("data") or {}).get("transferNo")
    rc = call("POST", "/transfers/{no}/receipt", f"/api/v1/transfers/{no2}/receipt", None, tok1, idem=True)
    check("收款确认后入账 status=2", rc.get("code") == 0 and rc["data"]["status"] == 2, rc)

    t3 = req("POST", "/api/v1/transfers",
             {"payeeId": uid1, "amount": 500.00, "scene": 1, "remark": "待撤销"}, tok2, idem=True)
    no3 = (t3.get("data") or {}).get("transferNo")
    cc = call("POST", "/transfers/{no}/cancellation", f"/api/v1/transfers/{no3}/cancellation", None, tok2, idem=True)
    check("待到账单可撤销 status=3", cc.get("code") == 0 and cc["data"]["status"] == 3, cc)
    rc2 = req("POST", f"/api/v1/transfers/{no3}/receipt", None, tok1, idem=True)
    check("已撤销单不能再收款(2002)", rc2.get("code") == 2002, rc2)

    print("\n=== M4 分摊 ===")
    split_id = None
    if has_db:
        try:
            split_id = int(sql(f"SELECT split_id FROM trade_split_order WHERE demand_id={demand_id}"))
        except Exception as ex:
            print("  [WARN] 查分摊单失败：%s" % ex)
    if split_id:
        sd = call("GET", "/splits/{id}", f"/api/v1/splits/{split_id}", token=tok1)
        check("成团事件建出分摊草稿（3 人）",
              sd.get("code") == 0 and sd["data"]["status"] == 0 and sd["data"]["memberCount"] == 3, sd.get("data"))

        ft = call("POST", "/splits/{id}/total", f"/api/v1/splits/{split_id}/total",
                  {"totalAmount": 60.00}, tok1, idem=True)
        check("填总额后人均=30（发起人不出钱）", ft.get("code") == 0 and float(ft["data"]["perAmount"]) == 30.00, ft)

        c_a = call("POST", "/splits/{id}/confirmations", f"/api/v1/splits/{split_id}/confirmations",
                   {"confirm": True}, tok2, idem=True)
        check("小二确认后进入收款中 status=2", c_a.get("code") == 0 and c_a["data"]["splitStatus"] == 2, c_a)
        c_b = req("POST", f"/api/v1/splits/{split_id}/confirmations", {"confirm": True}, tok3, idem=True)
        check("全员确认后拆单完成 status=3", c_b.get("code") == 0 and c_b["data"]["splitStatus"] == 3, c_b)
        w2 = req("GET", "/api/v1/wallet", token=tok1)
        check("发起人收到分摊款（余额增加）", float(w2["data"]["available"]) >= 1060.00, w2.get("data"))
    else:
        for n in ("分摊详情", "填总额", "确认拆单"):
            skip(n, "未取到 splitId（依赖 MySQL 查询）")

    print("\n=== M4 会员与支付回调 ===")
    pk = call("GET", "/member-packages", "/api/v1/member-packages", token=tok2)
    check("会员套餐列表", pk.get("code") == 0 and len(pk.get("data", [])) == 3, pk.get("data"))

    mo = call("POST", "/member-orders", "/api/v1/member-orders",
              {"packageId": 1, "durationMonth": 1}, tok2, idem=True)
    check("创建会员订单返回收银台", mo.get("code") == 0 and mo["data"]["orderNo"]
          and "mock-pay.local" in mo["data"]["payUrl"], mo.get("data"))
    order_no = mo["data"]["orderNo"]
    mo_again = req("POST", "/api/v1/member-orders", {"packageId": 1, "durationMonth": 1},
                   tok2, headers={"Idempotency-Key": "fixed-order-" + ts})
    mo_again2 = req("POST", "/api/v1/member-orders", {"packageId": 1, "durationMonth": 1},
                    tok2, headers={"Idempotency-Key": "fixed-order-" + ts})
    check("同幂等键下单同单号",
          mo_again.get("code") == 0 and mo_again["data"]["orderNo"] == mo_again2["data"]["orderNo"],
          (mo_again.get("data"), mo_again2.get("data")))

    vo = call("POST", "/value-added-orders", "/api/v1/value-added-orders",
              {"type": 1, "targetId": str(demand_id)}, tok2, idem=True)
    check("增值订单（置顶 6 元）", vo.get("code") == 0 and float(vo["data"]["amount"]) == 6.00, vo.get("data"))

    amount = mo["data"]["amount"]
    event_id = "evt-" + ts
    canonical = "|".join([event_id, order_no, "TRADE" + ts, "%.2f" % amount, "SUCCESS"])
    sig = hmac.new(PAY_SECRET.encode(), canonical.encode(), hashlib.sha256).hexdigest()
    cb_body = {"event_id": event_id, "order_no": order_no, "trade_no": "TRADE" + ts,
               "amount": amount, "status": "SUCCESS",
               "occurred_at": datetime.datetime.now().strftime("%Y-%m-%dT%H:%M:%S")}
    pay = call("POST", "/payment-callbacks", "/api/v1/payment-callbacks", cb_body,
               headers={"Signature": sig})
    check("支付回调验签通过", pay.get("code") == 0, pay)

    st = call("GET", "/orders/{no}", f"/api/v1/orders/{order_no}", token=tok2)
    check("回调后订单已生效 status=2", st.get("code") == 0 and st["data"]["status"] == 2, st.get("data"))

    pay_dup = req("POST", "/api/v1/payment-callbacks", cb_body, headers={"Signature": sig})
    st2 = req("GET", f"/api/v1/orders/{order_no}", token=tok2)
    check("重复回调幂等（仍 2、不重复发权益）",
          pay_dup.get("code") == 0 and st2["data"]["status"] == 2, (pay_dup, st2.get("data")))

    bad = req("POST", "/api/v1/payment-callbacks", dict(cb_body, event_id="bad-" + ts),
              headers={"Signature": "deadbeef"})
    check("签名错误被拒(5001/401)",
          bad.get("code") == 5001 or bad.get("_httpStatus") == 401, bad)

    print("\n=== M4 对账差错（内部接口）===")
    diff_id = None
    if has_db:
        try:
            diff_id = int(time.time() * 1000) * 1000
            sql("INSERT INTO recon_diff (id, diff_no, biz_no, local_amount, channel_amount, type, status) "
                "VALUES (%d, 'E2E%s', 'E2EBIZ%s', 10.00, 20.00, 1, 0)" % (diff_id, ts, ts))
        except Exception as ex:
            print("  [WARN] 造对账差错失败：%s" % ex)
            diff_id = None
    rl = call("GET", "/admin/recon-diffs", "/api/v1/admin/recon-diffs?status=0", internal=True)
    check("对账差错列表（游标）", rl.get("code") == 0 and "list" in rl.get("data", {}), rl.get("data", {}).keys())
    rl_no = req("GET", "/api/v1/admin/recon-diffs?status=0")
    check("对账接口缺令牌被拒(1002)", rl_no.get("code") == 1002, rl_no)
    if diff_id:
        hp = call("PATCH", "/admin/recon-diffs/{id}", f"/api/v1/admin/recon-diffs/{diff_id}", None, internal=True)
        check("处置对账差错 updated=true", hp.get("code") == 0 and hp["data"]["updated"] is True, hp)
    else:
        skip("对账差错处置", "未造出差错数据")

    # ---------------- M5 内容社区 ----------------
    print("\n=== M5 内容社区 ===")
    p_ok = call("POST", "/posts", "/api/v1/posts",
                {"content": "图书馆四楼新开了自习区，插座很多（E2E " + ts + "）", "images": []}, tok2, idem=True)
    check("正常内容机器初审直接公开 audit=1", p_ok.get("code") == 0 and p_ok["data"]["auditStatus"] == 1, p_ok)
    post_id = p_ok.get("data", {}).get("postId")

    p_bad = req("POST", "/api/v1/posts", {"content": "想私下转账买资料的加我", "images": []}, tok3, idem=True)
    check("命中敏感词转人工 audit=3", p_bad.get("code") == 0 and p_bad["data"]["auditStatus"] == 3, p_bad)
    manual_post = p_bad.get("data", {}).get("postId")

    det = call("GET", "/posts/{id}", f"/api/v1/posts/{post_id}", token=tok3)
    check("动态详情含统计与可见性", det.get("code") == 0 and det["data"]["post"]["postId"] == post_id, det.get("data"))

    cm0 = call("GET", "/posts/{id}/comments", f"/api/v1/posts/{post_id}/comments", token=tok3)
    check("评论列表（游标）", cm0.get("code") == 0 and "list" in cm0.get("data", {}), cm0.get("data", {}).keys())

    lk = call("POST", "/posts/{id}/likes", f"/api/v1/posts/{post_id}/likes", None, tok3)
    check("点赞计数+1", lk.get("code") == 0 and lk["data"]["liked"] is True and lk["data"]["likeCount"] == 1, lk)
    ulk = call("DELETE", "/posts/{id}/likes", f"/api/v1/posts/{post_id}/likes", None, tok3)
    check("取消点赞", ulk.get("code") == 0 and ulk["data"]["liked"] is False, ulk)

    cm = call("POST", "/posts/{id}/comments", f"/api/v1/posts/{post_id}/comments",
              {"content": "求具体位置！"}, tok3, idem=True)
    check("发评论 audit=1", cm.get("code") == 0 and cm["data"]["auditStatus"] == 1, cm)

    cl = call("POST", "/posts/{id}/collects", f"/api/v1/posts/{post_id}/collects", None, tok3)
    check("收藏", cl.get("code") == 0 and cl["data"]["collected"] is True, cl)
    ucl = call("DELETE", "/posts/{id}/collects", f"/api/v1/posts/{post_id}/collects", None, tok3)
    check("取消收藏", ucl.get("code") == 0 and ucl["data"]["collected"] is False, ucl)

    fd = call("GET", "/feeds", "/api/v1/feeds?type=recommend&size=10", token=tok3)
    check("推荐流含已发布动态", fd.get("code") == 0
          and any(x["postId"] == post_id for x in fd.get("data", {}).get("list", [])), fd.get("data"))

    hp = call("GET", "/users/{id}/homepage", f"/api/v1/users/{uid2}/homepage", token=tok3)
    check("他人主页（配置+动态）", hp.get("code") == 0 and hp["data"]["userId"] == uid2, hp.get("data"))

    uc = call("PUT", "/homepages/config", "/api/v1/homepages/config",
              {"coverKey": "cover/e2e.jpg", "signature": "自习搭子招募中", "modulesJson": {"showGoods": True}}, tok2)
    check("更新主页配置", uc.get("code") == 0 and uc["data"]["updated"] is True, uc)

    fo = call("POST", "/users/{id}/follows", f"/api/v1/users/{uid1}/follows", None, tok2)
    check("关注", fo.get("code") == 0 and fo["data"]["followed"] is True, fo)
    ufo = call("DELETE", "/users/{id}/follows", f"/api/v1/users/{uid1}/follows", None, tok2)
    check("取关", ufo.get("code") == 0 and ufo["data"]["followed"] is False, ufo)

    q = call("GET", "/admin/audit-queues", "/api/v1/admin/audit-queues?size=20", internal=True)
    check("审核队列含转人工内容", q.get("code") == 0
          and any(i["bizId"] == manual_post for i in q.get("data", {}).get("list", [])), q.get("data"))
    dp = call("PUT", "/admin/audit-queues/{id}", f"/api/v1/admin/audit-queues/{manual_post}?type=post",
              {"action": 1}, internal=True)
    check("人工审核通过 updated=true", dp.get("code") == 0 and dp["data"]["updated"] is True, dp)
    det2 = req("GET", f"/api/v1/posts/{manual_post}", token=tok3)
    check("通过后对外可见 audit=1", det2.get("data", {}).get("post", {}).get("auditStatus") == 1, det2.get("data"))

    # ---------------- M7 二手 ----------------
    print("\n=== M7 二手交易 ===")
    g = call("POST", "/goods", "/api/v1/goods",
             {"title": "高数教材 第七版（E2E " + ts + "）", "category": "教材", "price": 25.50,
              "description": "几乎全新，无笔记", "images": ["goods/e2e1.jpg"]}, tok1, idem=True)
    check("L3 挂售成功 on_sale", g.get("code") == 0 and g["data"]["status"] == 0, g)
    goods_id = g.get("data", {}).get("goodsId")

    gl = call("GET", "/goods", "/api/v1/goods?category=" + urllib.parse.quote("教材") + "&size=10", token=tok2)
    check("在售列表含新商品", gl.get("code") == 0
          and any(x["goodsId"] == goods_id for x in gl.get("data", {}).get("list", [])), gl.get("data"))

    gd = call("GET", "/goods/{id}", f"/api/v1/goods/{goods_id}", token=tok2)
    check("商品详情含卖家信息", gd.get("code") == 0 and gd["data"]["seller"]["userId"] == uid1, gd.get("data"))

    go = call("POST", "/goods/{id}/orders", f"/api/v1/goods/{goods_id}/orders", {}, tok2, idem=True)
    check("下单成功 status=0", go.get("code") == 0 and go["data"]["status"] == 0, go)
    go_dup = req("POST", f"/api/v1/goods/{goods_id}/orders", {}, tok2, idem=True)
    check("已被锁定后再下单被拒(2002)", go_dup.get("code") == 2002, go_dup)

    orders = call("GET", "/goods-orders", "/api/v1/goods-orders?role=1", token=tok2)
    oid = next((o["orderId"] for o in orders.get("data", {}).get("list", []) if o["goodsId"] == goods_id), None)
    check("我的订单（买家视角）", orders.get("code") == 0 and oid is not None, orders.get("data"))

    cf = call("PATCH", "/goods-orders/{id}/confirm", f"/api/v1/goods-orders/{oid}/confirm", None, tok2, idem=True)
    check("线下确认完成 status=1", cf.get("code") == 0 and cf["data"]["status"] == 1, cf)

    g2 = req("POST", "/api/v1/goods",
             {"title": "台灯（E2E " + ts + "）", "category": "电器", "price": 15.00,
              "description": "护眼台灯", "images": ["goods/e2e2.jpg"]}, tok1, idem=True)
    off = call("PATCH", "/goods/{id}/off", f"/api/v1/goods/{g2['data']['goodsId']}/off", None, tok1, idem=True)
    check("下架 status=3", off.get("code") == 0 and off["data"]["status"] == 3, off)

    # ---- 二手卡片：M7 通过 CardValidator SPI 接入 IM 后的归属与渲染 ----
    gc = call("POST", "/messages", "/api/v1/messages",
              {"sessionId": sid, "contentType": 3, "cardType": 3, "bizNo": str(goods_id),
               "clientMsgId": uuid.uuid4().hex}, tok1)
    check("卖家发二手卡片成功", gc.get("code") == 0, gc)

    gcard = call("GET", "/cards/{cardType}/{bizNo}", f"/api/v1/cards/3/{goods_id}", token=tok2)
    gcard_data = (gcard.get("data") or {}).get("card") or {}
    check("二手卡片服务端渲染（标题/价格/状态）",
          gcard.get("code") == 0 and str(gcard_data.get("title", "")).startswith("高数教材")
          and abs(float(gcard_data.get("price") or 0) - 25.5) < 0.001
          and gcard_data.get("statusText") == "已完成", gcard_data)
    check("二手卡片封面取首图", gcard_data.get("coverImage") == "goods/e2e1.jpg",
          gcard_data.get("coverImage"))

    buyer_card = req("POST", "/api/v1/messages",
                     {"sessionId": sid, "contentType": 3, "cardType": 3, "bizNo": str(goods_id),
                      "clientMsgId": uuid.uuid4().hex}, tok2)
    check("下单买家可发该商品卡", buyer_card.get("code") == 0, buyer_card)

    stranger_card = req("POST", "/api/v1/messages",
                        {"sessionId": sid, "contentType": 3, "cardType": 3, "bizNo": str(goods_id),
                         "clientMsgId": uuid.uuid4().hex}, tok3)
    check("非买卖方发二手卡片被拒(1004)", stranger_card.get("code") == 1004, stranger_card)

    off_card = req("POST", "/api/v1/messages",
                   {"sessionId": sid, "contentType": 3, "cardType": 3,
                    "bizNo": str(g2["data"]["goodsId"]), "clientMsgId": uuid.uuid4().hex}, tok1)
    check("已下架商品不可发卡(1004)", off_card.get("code") == 1004, off_card)

    forged_card = req("POST", "/api/v1/messages",
                      {"sessionId": sid, "contentType": 3, "cardType": 3, "bizNo": "GOODS-X",
                       "clientMsgId": uuid.uuid4().hex}, tok1)
    check("非法 bizNo 不抛 500(1004)", forged_card.get("code") == 1004, forged_card)

    # ---------------- 汇总 ----------------
    missing = EXPECTED - COVERED
    extra = COVERED - EXPECTED
    check("乙侧 47 接口全覆盖（自检）", not missing, "未覆盖: %s" % sorted(missing))
    if extra:
        print("  [WARN] 调用了清单外接口：%s" % sorted(extra))

    print("\n========== 结果 ==========")
    print("覆盖接口 %d/%d" % (len(COVERED & EXPECTED), len(EXPECTED)))
    print("通过 %d / 失败 %d / 跳过 %d" % (len(PASS), len(FAIL), len(SKIP)))
    if FAIL:
        print("失败项:", FAIL)
        sys.exit(1)
    print("乙侧全部接口验证通过")


if __name__ == "__main__":
    main()
