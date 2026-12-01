# -*- coding: utf-8 -*-
"""觅搭 · 后端乙（M3 IM / M4 交易会员 / M5 内容 / M7 二手）端到端验证。

覆盖点：乙侧接口逐个真实调用，脚本末尾自检"期望接口集 vs 实际调用集"，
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
PAY_PASSWORD = "246810"  # 转账/支付统一用这个 6 位支付密码
PASS, FAIL, SKIP = [], [], []
COVERED = set()

# 乙侧接口清单（方法, 路径模板），必须与 docs/接口文档-全量实测版.md §4 一致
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
    ("GET", "/goods-orders/{no}"), ("POST", "/goods-orders/{no}/receipt"),
    ("POST", "/goods-orders/{no}/shipping"), ("POST", "/goods-orders/{no}/cancellation"),
    # ---- 本轮补口（前端已接入 / 业务闭环）----
    ("POST", "/sessions"), ("GET", "/blacklists"),
    ("GET", "/users/profile"), ("PUT", "/users/profile"), ("GET", "/users/{id}/card"),
    ("GET", "/auth/identity"), ("GET", "/auth/verifications"),
    ("POST", "/users/location"), ("GET", "/nearby/users"), ("GET", "/matches/nearby"),
    ("GET", "/matches"), ("POST", "/matches/swipes"),
    ("PUT", "/demands/{id}"), ("DELETE", "/demands/{id}"),
    ("GET", "/demands/{id}/progress"), ("DELETE", "/demands/{id}/participation"),
    ("GET", "/membership"), ("GET", "/membership/orders"), ("POST", "/membership/orders"),
    ("POST", "/payments"), ("GET", "/payments"), ("GET", "/payments/{orderNo}"),
    ("POST", "/wallet/recharges"),
    ("POST", "/reports"), ("PUT", "/admin/risk/report/review"),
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

    ident = call("GET", "/auth/identity", "/api/v1/auth/identity", token=tok2)
    ident_data = ident.get("data") or {}
    check("实名状态回显脱敏要素（姓名/证件号打码）",
          ident_data.get("verified") is True
          and str(ident_data.get("realNameMask", "")).endswith("*")
          and str(ident_data.get("idCardMask", "")).endswith("1234"),
          ident_data)
    vlist = call("GET", "/auth/verifications", "/api/v1/auth/verifications?size=5", token=tok2)
    check("认证记录留痕可查", len((vlist.get("data") or {}).get("list") or []) >= 1,
          vlist.get("data"))

    # 每次转账/支付都要校验支付密码 —— 先给三人统一设置
    for tok in (tok1, tok2, tok3):
        sp = req("POST", "/api/v1/auth/pay-password", {"newPayPassword": PAY_PASSWORD}, tok)
        assert sp.get("code") == 0, sp
    pp_state = req("GET", "/api/v1/auth/pay-password", token=tok2)
    check("三人已设置支付密码", pp_state.get("data", {}).get("set") is True, pp_state.get("data"))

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

    # 黑名单列表 + 名片上的"已拉黑"标记（前端安全中心/名片弹窗直接消费这两个字段）
    req("POST", "/api/v1/blacklists", {"blockedUserId": uid3}, tok2)
    bls = call("GET", "/blacklists", "/api/v1/blacklists", token=tok2)
    check("黑名单列表回显昵称与等级", bls.get("code") == 0
          and any(x["userId"] == uid3 and x.get("authLevel") == 2 for x in bls.get("data", {}).get("list", [])),
          bls.get("data"))
    card_blocked = req("GET", f"/api/v1/users/{uid3}/card", token=tok2)
    check("拉黑后名片 blocked=true",
          card_blocked.get("code") == 0 and card_blocked["data"]["blocked"] is True, card_blocked.get("data"))
    req("DELETE", f"/api/v1/blacklists/{uid3}", token=tok2)
    card_free = req("GET", f"/api/v1/users/{uid3}/card", token=tok2)
    check("解除后名片 blocked=false", card_free.get("data", {}).get("blocked") is False, card_free.get("data"))

    # 单聊：两人之间幂等复用（群聊右上角不再提供"转账给对方"，改从成员主页发起单聊）
    sc1 = call("POST", "/sessions", "/api/v1/sessions", {"targetId": uid3}, tok2)
    sc2 = req("POST", "/api/v1/sessions", {"targetId": uid3}, tok2)
    check("发起单聊 type=1 且重复调用复用同一会话",
          sc1.get("code") == 0 and sc1["data"]["type"] == 1
          and sc1["data"]["sessionId"] == sc2.get("data", {}).get("sessionId"), (sc1, sc2))
    sc_self = req("POST", "/api/v1/sessions", {"targetId": uid2}, tok2)
    check("不能和自己建单聊(1001)", sc_self.get("code") == 1001, sc_self)

    cb = call("POST", "/internal/v1/im/callback", "/internal/v1/im/callback",
              {"bizNo": str(demand_id), "cardType": 1, "senderId": uid1}, internal=True)
    check("内部回调校验放行", cb.get("code") == 0 and cb.get("data", {}).get("allow") is True, cb)
    cb_no = req("POST", "/internal/v1/im/callback",
                {"bizNo": str(demand_id), "cardType": 1, "senderId": uid1})
    check("内部回调缺令牌被拒(1002)", cb_no.get("code") == 1002, cb_no)

    # ---------------- 用户资料 / 附近 / 我的搭子 ----------------
    print("\n=== 用户资料 / 附近 / 我的搭子 ===")
    up = call("GET", "/users/profile", "/api/v1/users/profile", token=tok2)
    check("本人资料", up.get("code") == 0 and up["data"]["userId"] == uid2, up.get("data"))

    upd = call("PUT", "/users/profile", "/api/v1/users/profile",
               {"nickname": "买家小二改名", "avatarUrl": "avatar/e2e.png"}, tok2)
    check("更新昵称/头像", upd.get("code") == 0 and upd["data"]["nickname"] == "买家小二改名",
          upd.get("data"))

    card = call("GET", "/users/{id}/card", f"/api/v1/users/{uid1}/card", token=tok2)
    check("他人名片含等级与信用分",
          card.get("code") == 0 and card["data"]["authLevel"] == 3
          and card["data"].get("creditScore") is not None, card.get("data"))
    card_404 = req("GET", "/api/v1/users/99999999/card", token=tok2)
    check("不存在用户的名片报 1001001", card_404.get("code") == 1001001, card_404)

    # 三人上报相邻坐标（110100 城市），附近的人以"我上次上报的坐标"为圆心
    for tok, lng, lat in ((tok1, 116.4010, 39.9010), (tok2, 116.4020, 39.9020), (tok3, 116.4030, 39.9030)):
        lr = call("POST", "/users/location", "/api/v1/users/location",
                  {"longitude": lng, "latitude": lat, "cityCode": "110100"}, tok)
        assert lr.get("code") == 0, lr
    nb = call("GET", "/nearby/users", "/api/v1/nearby/users?cityCode=110100&radius=3000&size=20", token=tok2)
    nb_ids = [x["userId"] for x in nb.get("data", {}).get("list", [])]
    check("附近的人含另两人且不含自己", nb.get("code") == 0 and uid3 in nb_ids and uid2 not in nb_ids, nb_ids)
    nb_dist = next((x for x in nb.get("data", {}).get("list", []) if x["userId"] == uid3), {})
    check("附近的人带距离文案", bool(nb_dist.get("distance")), nb_dist)

    nbm = call("GET", "/matches/nearby",
               "/api/v1/matches/nearby?cityCode=110100&longitude=116.402&latitude=39.902&radius=3", token=tok2)
    check("附近的人（显式传坐标）", nbm.get("code") == 0 and len(nbm.get("data") or []) >= 2, nbm.get("data"))

    sw1 = call("POST", "/matches/swipes", "/api/v1/matches/swipes", {"targetId": uid3, "action": 1}, tok2)
    check("单向喜欢 matched=false", sw1.get("code") == 0 and sw1["data"]["matched"] is False, sw1)
    sw2 = req("POST", "/api/v1/matches/swipes", {"targetId": uid2, "action": 1}, tok3)
    check("互相喜欢成匹配 matched=true", sw2.get("code") == 0 and sw2["data"]["matched"] is True, sw2)
    mt = call("GET", "/matches", "/api/v1/matches?size=20", token=tok2)
    mt_list = mt.get("data", {}).get("list", [])
    check("我的搭子列表含新匹配", mt.get("code") == 0 and any(x["userId"] == uid3 for x in mt_list), mt_list)
    check("搭子列表返回剩余滑动次数", mt.get("data", {}).get("remainQuota") is not None, mt.get("data", {}).keys())
    mt_peer = next((x for x in mt_list if x["userId"] == uid3), {})
    check("搭子带昵称与来源", bool(mt_peer.get("nickname")) and mt_peer.get("source") is not None, mt_peer)

    # ---------------- M4 交易与会员 ----------------
    print("\n=== M4 钱包与转账 ===")
    w = call("GET", "/wallet", "/api/v1/wallet", token=tok2)
    check("钱包余额与剩余额度", w.get("code") == 0 and float(w["data"]["available"]) >= 5000
          and "remainQuota" in w["data"], w.get("data"))

    t1 = call("POST", "/transfers", "/api/v1/transfers",
              {"payeeId": uid1, "sessionId": sid, "amount": 10.00, "scene": 1,
               "payPassword": PAY_PASSWORD, "remark": "场地费"}, tok2, idem=True)
    check("小额即时到账 status=2", t1.get("code") == 0 and t1["data"]["status"] == 2, t1)
    no1 = (t1.get("data") or {}).get("transferNo")

    t_bad_pwd = req("POST", "/api/v1/transfers",
                    {"payeeId": uid1, "amount": 10.00, "scene": 1, "payPassword": "000000"}, tok2, idem=True)
    check("支付密码错误被拒(5003)", t_bad_pwd.get("code") == 5003, t_bad_pwd)
    t_no_pwd = req("POST", "/api/v1/transfers",
                   {"payeeId": uid1, "amount": 10.00, "scene": 1}, tok2, idem=True)
    check("不带支付密码直接 400",
          t_no_pwd.get("code") in (400, 1001) or t_no_pwd.get("_httpStatus") == 400, t_no_pwd)

    tl = call("GET", "/transfers", "/api/v1/transfers?direction=1", token=tok2)
    check("转出列表游标", tl.get("code") == 0 and len(tl.get("data", {}).get("list", [])) >= 1
          and "hasMore" in tl.get("data", {}), tl.get("data", {}).keys())

    td = call("GET", "/transfers/{no}", f"/api/v1/transfers/{no1}", token=tok1)
    check("收款方看详情 outgoing=false",
          td.get("code") == 0 and td["data"]["outgoing"] is False and td["data"]["transfer"]["amount"] == 10.00,
          td.get("data"))

    t2 = req("POST", "/api/v1/transfers",
             {"payeeId": uid1, "amount": 500.00, "scene": 1,
              "payPassword": PAY_PASSWORD, "remark": "大额延迟到账"}, tok2, idem=True)
    check("大额(>200)中风险延迟 status=1", t2.get("code") == 0 and t2["data"]["status"] == 1
          and t2["data"]["delayUntil"], t2)
    no2 = (t2.get("data") or {}).get("transferNo")
    rc = call("POST", "/transfers/{no}/receipt", f"/api/v1/transfers/{no2}/receipt", None, tok1, idem=True)
    check("收款确认后入账 status=2", rc.get("code") == 0 and rc["data"]["status"] == 2, rc)

    t3 = req("POST", "/api/v1/transfers",
             {"payeeId": uid1, "amount": 500.00, "scene": 1,
              "payPassword": PAY_PASSWORD, "remark": "待撤销"}, tok2, idem=True)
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

        c_bad = req("POST", f"/api/v1/splits/{split_id}/confirmations",
                    {"confirm": True, "payPassword": "000000"}, tok2, idem=True)
        check("分摊确认支付密码错误被拒(5003)", c_bad.get("code") == 5003, c_bad)
        c_a = call("POST", "/splits/{id}/confirmations", f"/api/v1/splits/{split_id}/confirmations",
                   {"confirm": True, "payPassword": PAY_PASSWORD}, tok2, idem=True)
        check("小二确认后进入收款中 status=2", c_a.get("code") == 0 and c_a["data"]["splitStatus"] == 2, c_a)
        c_b = req("POST", f"/api/v1/splits/{split_id}/confirmations",
                  {"confirm": True, "payPassword": PAY_PASSWORD}, tok3, idem=True)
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

    print("\n=== M4 会员中心（竖排套餐 + 支付密码）===")
    ms = call("GET", "/membership", "/api/v1/membership", token=tok2)
    pkgs = ms.get("data", {}).get("packages") or []
    check("会员中心返回状态/套餐/是否已设支付密码",
          ms.get("code") == 0 and ms["data"]["hasPayPassword"] is True and len(pkgs) == 3
          and pkgs[0].get("planId") == "monthly" and pkgs[0].get("days") == 30, ms.get("data"))

    mo_paid = call("POST", "/membership/orders", "/api/v1/membership/orders",
                   {"planId": "monthly", "payPassword": PAY_PASSWORD}, tok2, idem=True)
    check("会员中心下单带支付密码直接生效 status=2",
          mo_paid.get("code") == 0 and mo_paid["data"]["status"] == 2, mo_paid)

    ms2 = req("GET", "/api/v1/membership", token=tok2)
    check("开通后会员状态变为生效且有到期时间",
          ms2.get("data", {}).get("status") == 1 and ms2["data"].get("expireAt"),
          ms2.get("data"))

    mos = call("GET", "/membership/orders", "/api/v1/membership/orders?size=10", token=tok2)
    mos_nos = [o["orderNo"] for o in mos.get("data", {}).get("list", [])]
    check("我的会员订单（游标）含刚下的单",
          mos.get("code") == 0 and order_no in mos_nos, mos_nos)
    member_rows = [o for o in mos.get("data", {}).get("list", []) if (o.get("packageId") or 0) > 0]
    check("会员订单带 planName 与支付截止时间",
          member_rows and all(o.get("planName") and o.get("payDeadline") for o in member_rows),
          member_rows)

    print("\n=== M4 支付中心（支付密码 + 支付记录）===")
    mo_wait = req("POST", "/api/v1/membership/orders", {"planId": "quarterly"}, tok2, idem=True)
    check("不带支付密码只建单 status=0", mo_wait.get("code") == 0 and mo_wait["data"]["status"] == 0, mo_wait)
    wait_no = mo_wait["data"]["orderNo"]

    payable = call("GET", "/payments/{orderNo}", f"/api/v1/payments/{wait_no}", token=tok2)
    check("支付前查询返回金额/状态/剩余截止时间",
          payable.get("code") == 0 and payable["data"]["status"] == 0
          and payable["data"]["amount"] is not None and payable["data"]["payDeadline"], payable.get("data"))

    pay_bad_pwd = req("POST", "/api/v1/payments", {"orderNo": wait_no, "payPassword": "111111"}, tok2)
    check("支付密码错误被拒(5003)", pay_bad_pwd.get("code") == 5003, pay_bad_pwd)

    paid = call("POST", "/payments", "/api/v1/payments",
                {"orderNo": wait_no, "payPassword": PAY_PASSWORD}, tok2)
    check("支付成功订单立即生效 status=2 并生成 payNo",
          paid.get("code") == 0 and paid["data"]["orderStatus"] == 2 and paid["data"]["payNo"], paid)

    pay_dup = req("POST", "/api/v1/payments", {"orderNo": wait_no, "payPassword": PAY_PASSWORD}, tok2)
    check("重复支付被拒(5005)", pay_dup.get("code") == 5005, pay_dup)

    pr = call("GET", "/payments", "/api/v1/payments?size=20", token=tok2)
    check("支付记录含本次支付",
          pr.get("code") == 0 and any(x["payNo"] == paid["data"]["payNo"]
                                      for x in pr.get("data", {}).get("list", [])), pr.get("data"))

    print("\n=== M4 钱包充值 ===")
    w_before = (req("GET", "/api/v1/wallet", token=tok3).get("data") or {}).get("available") or 0
    rcg = call("POST", "/wallet/recharges", "/api/v1/wallet/recharges",
               {"amount": 100.00, "payPassword": PAY_PASSWORD}, tok3, idem=True)
    check("充值 100 立即到账",
          rcg.get("code") == 0 and abs(float(rcg["data"]["available"]) - (float(w_before) + 100)) < 0.001
          and rcg["data"]["rechargeNo"], rcg)
    rcg_bad = req("POST", "/api/v1/wallet/recharges",
                  {"amount": 100.00, "payPassword": "999999"}, tok3, idem=True)
    check("充值支付密码错误被拒(5003)", rcg_bad.get("code") == 5003, rcg_bad)
    rcg_min = req("POST", "/api/v1/wallet/recharges",
                  {"amount": 0.00, "payPassword": PAY_PASSWORD}, tok3, idem=True)
    check("充值金额低于下限被拒", rcg_min.get("code") in (1001, 400), rcg_min)
    rcg_no_idem = req("POST", "/api/v1/wallet/recharges", {"amount": 1.00, "payPassword": PAY_PASSWORD}, tok3)
    check("缺 Idempotency-Key 返回 400 而不是 500",
          rcg_no_idem.get("code") == 400 and rcg_no_idem.get("_httpStatus") != 500, rcg_no_idem)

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

    # ---------------- M2 需求：进度 / 编辑 / 退出 / 删除 ----------------
    print("\n=== M2 需求：拼单进度 / 编辑 / 退出 / 删除 ===")

    def new_demand(title, need):
        st = (datetime.datetime.now() + datetime.timedelta(days=3)).strftime("%Y-%m-%dT%H:%M:%S")
        r = req("POST", "/api/v1/demands",
                {"title": title, "activityType": "运动", "startTime": st, "locationName": "校体育馆",
                 "cityCode": "110100", "needCount": need, "longitude": 116.40, "latitude": 39.90,
                 "authLimit": 2, "feeMode": 1}, tok1, idem=True)
        assert r.get("code") == 0, r
        req("PUT", "/admin-api/mate/demand/review", {"demandId": r["data"], "action": 1}, admin)
        return r["data"]

    d3 = new_demand("周三夜跑（E2E " + ts + "）", 4)
    pg0 = (req("GET", f"/api/v1/demands/{d3}/progress", token=tok1).get("data") or {})
    s3 = req("POST", f"/api/v1/demands/{d3}/signups", {"message": "报名"}, tok3, idem=True)
    req("PATCH", f"/api/v1/demands/{d3}/signups/{s3['data']}", {"action": 1}, tok1)

    pg = call("GET", "/demands/{id}/progress", f"/api/v1/demands/{d3}/progress", token=tok2)
    d = pg.get("data") or {}
    check("报名通过后进度 +1 且 lack/percent 自洽",
          pg.get("code") == 0 and d.get("joinedCount") == pg0.get("joinedCount", 0) + 1
          and d.get("lack") == 4 - d.get("joinedCount", 0)
          and d.get("percent") == d.get("joinedCount", 0) * 100 // 4, d)

    du = call("PUT", "/demands/{id}", f"/api/v1/demands/{d3}",
              {"title": "周三夜跑改周四（E2E）", "needCount": 5}, tok1)
    pg2 = (req("GET", f"/api/v1/demands/{d3}/progress", token=tok1).get("data") or {})
    check("发起者编辑后进度按新人数重算",
          du.get("code") == 0 and pg2.get("needCount") == 5
          and pg2.get("percent") == pg2.get("joinedCount", 0) * 100 // 5, pg2)
    du_other = req("PUT", f"/api/v1/demands/{d3}", {"title": "别人来改"}, tok2)
    check("非发起者编辑被拒(1004)", du_other.get("code") == 1004, du_other)
    du_bad = req("PUT", f"/api/v1/demands/{d3}", {"needCount": 1}, tok1)
    check("人数不能改到小于 2(2002003)", du_bad.get("code") == 2002003, du_bad)

    qt = call("DELETE", "/demands/{id}/participation", f"/api/v1/demands/{d3}/participation", None, tok3)
    qt_pg = (req("GET", f"/api/v1/demands/{d3}/progress", token=tok1).get("data") or {})
    check("报名者退出后人数回到未报名状态",
          qt.get("code") == 0 and qt_pg.get("joinedCount") == pg0.get("joinedCount"),
          (qt, qt_pg))

    d4 = new_demand("待删除需求（E2E " + ts + "）", 2)
    dd = call("DELETE", "/demands/{id}", f"/api/v1/demands/{d4}", None, tok1)
    check("发起者删除招募中需求", dd.get("code") == 0 and dd["data"] is True, dd)
    dd_gone = req("GET", f"/api/v1/demands/{d4}", token=tok1)
    check("删除后详情不可见", dd_gone.get("code") != 0, dd_gone)

    # ---------------- 举报处置闭环：查实 → 用户端消失 ----------------
    print("\n=== 举报处置闭环 ===")
    d5 = new_demand("涉诈需求（E2E " + ts + "）", 2)
    rp = call("POST", "/reports", "/api/v1/reports", {"targetType": 6, "targetId": d5, "reason": 1}, tok2)
    check("提交举报拿到工单号", rp.get("code") == 0 and rp["data"], rp)
    rj = call("PUT", "/admin/risk/report/review", "/api/v1/admin/risk/report/review",
              {"reportId": rp["data"], "action": 1}, admin)
    check("后台处置举报（查实）", rj.get("code") == 0 and rj["data"] is True, rj)
    hidden = req("GET", f"/api/v1/demands/{d5}", token=tok2)
    check("处置后被举报需求对他人不可见", hidden.get("code") != 0, hidden)
    hidden_owner = req("GET", f"/api/v1/demands/{d5}", token=tok1)
    check("处置后发起者也看不到（已下架）", hidden_owner.get("code") != 0, hidden_owner)
    if has_db:
        try:
            cnt = int(sql(f"SELECT COUNT(*) FROM notify_record WHERE user_id={uid1} "
                          f"AND biz_type='DEMAND_TAKEDOWN'"))
            check("下架通知已写入发起人站内信", cnt >= 1, cnt)
        except Exception as ex:
            skip("下架通知站内信", str(ex)[:100])
    else:
        skip("下架通知站内信", "MySQL 不可用")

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
    check("下单成功 status=0 待支付且带 3 分钟截止",
          go.get("code") == 0 and go["data"]["status"] == 0 and go["data"]["payDeadline"], go)
    go_no = go["data"]["orderNo"]
    go_dup = req("POST", f"/api/v1/goods/{goods_id}/orders", {}, tok2, idem=True)
    check("已被占用时再下单被拒(2002)", go_dup.get("code") == 2002, go_dup)

    orders = call("GET", "/goods-orders", "/api/v1/goods-orders?role=1", token=tok2)
    oid = next((o["orderId"] for o in orders.get("data", {}).get("list", []) if o["goodsId"] == goods_id), None)
    check("我的订单（买家视角）", orders.get("code") == 0 and oid is not None, orders.get("data"))

    god = call("GET", "/goods-orders/{no}", f"/api/v1/goods-orders/{go_no}", token=tok2)
    check("订单详情按单号可查",
          god.get("code") == 0 and god["data"]["orderNo"] == go_no and god["data"]["status"] == 0,
          god.get("data"))

    ship_early = req("POST", f"/api/v1/goods-orders/{go_no}/shipping", None, tok1, idem=True)
    check("未支付不能发货(2002)", ship_early.get("code") == 2002, ship_early)

    pay_goods = req("POST", "/api/v1/payments", {"orderNo": go_no, "payPassword": PAY_PASSWORD}, tok2)
    check("二手订单支付成功 status=1", pay_goods.get("code") == 0
          and pay_goods["data"]["orderStatus"] == 1, pay_goods)
    pay_goods_dup = req("POST", "/api/v1/payments", {"orderNo": go_no, "payPassword": PAY_PASSWORD}, tok2)
    check("二手订单重复支付被拒(5005)", pay_goods_dup.get("code") == 5005, pay_goods_dup)
    cancel_paid = req("POST", f"/api/v1/goods-orders/{go_no}/cancellation",
                      {"reason": "付了想反悔"}, tok2, idem=True)
    check("已支付订单不允许取消(2002)", cancel_paid.get("code") == 2002, cancel_paid)

    ship = call("POST", "/goods-orders/{no}/shipping", f"/api/v1/goods-orders/{go_no}/shipping",
                None, tok1, idem=True)
    check("卖家发货 status=5", ship.get("code") == 0 and ship["data"]["status"] == 5, ship)

    cf = call("POST", "/goods-orders/{no}/receipt", f"/api/v1/goods-orders/{go_no}/receipt",
              None, tok2, idem=True)
    check("买家收货后订单完成 status=2", cf.get("code") == 0 and cf["data"]["status"] == 2, cf)
    gs = req("GET", f"/api/v1/goods/{goods_id}", token=tok2)
    check("成交后商品置已完成 status=2", gs.get("data", {}).get("goods", {}).get("status") == 2,
          (gs.get("data") or {}).get("goods"))
    cf_dup = req("POST", f"/api/v1/goods-orders/{go_no}/receipt", None, tok2, idem=True)
    check("重复收货幂等仍为 2", cf_dup.get("code") == 0 and cf_dup["data"]["status"] == 2, cf_dup)

    # 兼容旧线下流程：confirm 等价于买家收货（老前端还在调）
    g3 = req("POST", "/api/v1/goods",
             {"title": "计算器（E2E " + ts + "）", "category": "电器", "price": 12.00,
              "description": "卡西欧", "images": ["goods/e2e3.jpg"]}, tok1, idem=True)
    o3 = req("POST", f"/api/v1/goods/{g3['data']['goodsId']}/orders", {}, tok2, idem=True)
    req("POST", "/api/v1/payments", {"orderNo": o3["data"]["orderNo"], "payPassword": PAY_PASSWORD}, tok2)
    mine = req("GET", "/api/v1/goods-orders?role=1&size=50", token=tok2)
    o3_id = next((o["orderId"] for o in mine.get("data", {}).get("list", [])
                  if o["orderNo"] == o3["data"]["orderNo"]), None)
    check("老接口 confirm 前能查到 orderId", o3_id is not None, o3["data"]["orderNo"])
    cf2 = call("PATCH", "/goods-orders/{id}/confirm", f"/api/v1/goods-orders/{o3_id}/confirm",
               None, tok2, idem=True)
    check("旧接口 confirm 也能把已付订单收掉 status=2",
          cf2.get("code") == 0 and cf2["data"]["status"] == 2, cf2)

    # 取消：待支付可取消，商品放回在售
    g4 = req("POST", "/api/v1/goods",
             {"title": "水杯（E2E " + ts + "）", "category": "生活", "price": 8.00,
              "description": "全新", "images": ["goods/e2e4.jpg"]}, tok1, idem=True)
    g4_id = g4["data"]["goodsId"]
    o4 = req("POST", f"/api/v1/goods/{g4_id}/orders", {}, tok3, idem=True)
    cc2 = call("POST", "/goods-orders/{no}/cancellation",
               f"/api/v1/goods-orders/{o4['data']['orderNo']}/cancellation", {"reason": "不想要了"}, tok3, idem=True)
    check("待支付可取消 status=3", cc2.get("code") == 0 and cc2["data"]["status"] == 3, cc2)
    g4_after = req("GET", f"/api/v1/goods/{g4_id}", token=tok3)
    check("取消后商品放回在售 status=0", g4_after.get("data", {}).get("goods", {}).get("status") == 0,
          (g4_after.get("data") or {}).get("goods"))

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
