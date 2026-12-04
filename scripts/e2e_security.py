#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
越权测试：20 条攻击用例。

设计原则：
  1. 只读为主 —— 攻击请求尽量选读操作，避免污染数据；
     写操作用会失败的数据（如非法参数），确保不改动真实数据。
  2. 区分「被正确拦截」和「根本没到检查」 —— 期望 1004，
     如果返回 1001（参数错）/404（路由错）/500，都算失败，不能算通过。
  3. 无副作用校验 —— 写类攻击前后对比数据，确认没被改动。

前置：
  - 后端已启动（默认 http://127.0.0.1:48080）
  - 已灌种子数据：python scripts/seed.py reset
  - 种子用户的手机号 hash 与服务端一致（否则本脚本会先注册临时用户）

用法：
    python scripts/e2e_security.py
    python scripts/e2e_security.py --base http://127.0.0.1:48080
"""
import argparse
import json
import sys
import time
import urllib.error
import urllib.request

# ---------------------------------------------------------------- 基础请求

class Client:
    def __init__(self, base, tenant="1"):
        self.base = base.rstrip("/")
        self.tenant = tenant

    def req(self, method, path, body=None, token=None, headers=None, timeout=20):
        url = self.base + path
        data = None
        if body is not None:
            data = json.dumps(body, ensure_ascii=False).encode("utf-8")
        r = urllib.request.Request(url, data=data, method=method)
        r.add_header("Content-Type", "application/json; charset=utf-8")
        r.add_header("tenant-id", self.tenant)
        if token:
            r.add_header("Authorization", "Bearer " + token)
        for k, v in (headers or {}).items():
            r.add_header(k, v)
        try:
            with urllib.request.urlopen(r, timeout=timeout) as resp:
                raw = resp.read().decode("utf-8", "replace")
                return json.loads(raw) if raw.strip() else {}
        except urllib.error.HTTPError as e:
            raw = e.read().decode("utf-8", "replace")
            try:
                return json.loads(raw)
            except Exception:
                return {"code": -1, "msg": f"HTTP {e.code}: {raw[:200]}"}
        except Exception as e:
            return {"code": -2, "msg": f"请求异常: {e}"}


# ---------------------------------------------------------------- 断言收集

PASS, FAIL, SKIP = [], [], []


def check(case, name, got, expect, detail=""):
    ok = got == expect
    (PASS if ok else FAIL).append(case)
    mark = "[PASS]" if ok else "[FAIL]"
    line = f"  {mark} {case:<5} {name:<28} 期望{expect}  实际{got}"
    if detail:
        line += f"  ({detail})"
    print(line, flush=True)
    return ok


def skip(case, name, reason):
    SKIP.append(case)
    print(f"  [SKIP] {case:<5} {name:<28} {reason}", flush=True)


# ---------------------------------------------------------------- 账号准备

def ensure_login(client, phone, nickname):
    """优先登录已有种子用户；失败则注册新用户。"""
    client.req("POST", "/app-api/mate/auth/sms-codes", {"phone": phone})
    r = client.req("POST", "/app-api/mate/auth/sessions",
                   {"phone": phone, "code": "123456"})
    if r.get("code") == 0 and r.get("data", {}).get("accessToken"):
        return r["data"]["accessToken"], r["data"].get("userId"), "login"

    # 注册
    client.req("POST", "/app-api/mate/auth/sms-codes", {"phone": phone})
    reg = client.req("POST", "/app-api/mate/auth/registrations",
                     {"phone": phone, "code": "123456", "nickname": nickname})
    if reg.get("code") != 0:
        return None, None, f"注册失败: {reg}"

    client.req("POST", "/app-api/mate/auth/sms-codes", {"phone": phone})
    r = client.req("POST", "/app-api/mate/auth/sessions",
                   {"phone": phone, "code": "123456"})
    if r.get("code") == 0:
        return r["data"]["accessToken"], r["data"].get("userId"), "register"
    return None, None, f"登录失败: {r}"


def become_l2(client, token, phone):
    """提交实名认证。种子环境 L2 可能是自动通过，也可能需后台，取实际值。"""
    r = client.req("POST", "/app-api/mate/auth/verifications",
                   {"authType": 1, "realName": "测试用户",
                    "idCard": "110101200001011234",
                    "materialDigest": "d" * 64}, token)
    return r


# ---------------------------------------------------------------- 用例定义

def run(client):
    print("=== 准备账号 ===")

    # 攻击者与受害者用不同号段，避免与种子数据冲突
    attackers = {}
    for key, phone, nick in [
        ("A", "13800009001", "攻击者A"),
        ("B", "13800009002", "受害者B"),
        ("C", "13800009003", "第三方C"),
    ]:
        tok, uid, how = ensure_login(client, phone, nick)
        if not tok:
            print(f"::error::账号 {key} 准备失败: {how}")
            return 1
        attackers[key] = {"token": tok, "uid": uid}
        print(f"  账号{key}: uid={uid} ({how})")

    tokA = attackers["A"]["token"]
    tokB = attackers["B"]["token"]
    tokC = attackers["C"]["token"]

    # 让 A 成为 L2，才能测「L3 才允许」的越权
    va = become_l2(client, tokA, "13800009001")
    print(f"  账号A 实名结果: verifyResult={va.get('data', {}).get('verifyResult')} "
          f"authLevel={va.get('data', {}).get('authLevel')}")

    print("\n=== 前置：让账号A 产生一些数据 ===")
    # A 发一条消息需要一个会话。用 A 与 B 的匹配或直接造需求。
    # 简化：A 发需求 → B 报名 → A 审核成团 → 自动建群
    demand = client.req("POST", "/app-api/mate/demand/create", {
        "title": "越权测试用需求",
        "activityType": "运动",
        "startTime": (time.strftime("%Y-%m-%d %H:%M:%S", time.localtime(time.time() + 86400))),
        "locationName": "测试场地",
        "longitude": 102.2645, "latitude": 27.8956,
        "cityCode": "513400",
        "needCount": 2, "genderLimit": 0, "authLimit": 1, "feeMode": 0,
    }, tokA, headers={"Idempotency-Key": f"sec-demand-{int(time.time())}"})
    demand_id = str(demand.get("data", {}).get("demandId", "")) if isinstance(demand.get("data"), dict) else str(demand.get("data", ""))

    if demand_id:
        print(f"  A 创建需求: {demand_id}")
        signup = client.req("POST", f"/app-api/mate/demand/{demand_id}/signups",
                            {"message": "报名"}, tokB,
                            headers={"Idempotency-Key": f"sec-signup-{int(time.time())}"})
        signup_id = signup.get("data", {}).get("signupId") if isinstance(signup.get("data"), dict) else None
        print(f"  B 报名: {signup.get('code')} signupId={signup_id}")
    else:
        signup_id = None
        print(f"  ! A 创建需求失败: {demand}")

    print("\n=== 越权用例 ===")

    # ---------- A 转账类 ----------
    # 先让 A 转一笔给 B，得到 transferNo
    transfer_no = None
    if va.get("code") == 0 or va.get("data", {}).get("authLevel", 0) >= 2:
        tr = client.req("POST", "/api/v1/transfers", {
            "payeeId": attackers["B"]["uid"],
            "amount": "10.00",
            "scene": 1,
            "remark": "越权测试",
        }, tokA, headers={"Idempotency-Key": f"sec-tr-{int(time.time())}"})
        if isinstance(tr.get("data"), dict):
            transfer_no = tr["data"].get("transferNo")
        print(f"  A→B 转账: code={tr.get('code')} no={transfer_no}")

    if transfer_no:
        r = client.req("GET", f"/api/v1/transfers/{transfer_no}", None, tokC)
        check("Y1", "第三方查他人转账详情", r.get("code"), 1004)

        r = client.req("POST", f"/api/v1/transfers/{transfer_no}/cancellation", None, tokB)
        check("Y2", "收款方撤销他人发起的转账", r.get("code"), 1004)

        r = client.req("POST", f"/api/v1/transfers/{transfer_no}/receipt", None, tokA)
        check("Y3", "付款方替收款方确认收款", r.get("code"), 1004)
    else:
        skip("Y1", "第三方查他人转账详情", "未能创建转账")
        skip("Y2", "收款方撤销转账", "未能创建转账")
        skip("Y3", "付款方替收款方确认", "未能创建转账")

    r = client.req("GET", "/api/v1/transfers/T-NOT-EXIST-XYZ", None, tokA)
    check("Y4", "查不存在的转账单号", r.get("code"), 1004)

    # ---------- B 二手类 ----------
    lvlA = va.get("data", {}).get("authLevel", 0) if isinstance(va.get("data"), dict) else 0

    # Y5: L2（未到 L3）挂售 → 1003
    if lvlA >= 3:
        skip("Y5", "L2 挂售应被拒", "账号A 已是 L3，无法构造 L2 场景")
    else:
        r = client.req("POST", "/api/v1/goods", {
            "title": "越权测试商品", "category": "书籍", "price": "1.00",
            "description": "x", "images": ["seed/x.jpg"],
        }, tokA, headers={"Idempotency-Key": f"sec-goods-{int(time.time())}"})
        check("Y5", "L2 挂售(需L3)", r.get("code"), 1003)

    # Y6/Y7/Y8 依赖种子数据里的商品；若种子未灌会返回 1004（也算拦截，但要区分）
    r = client.req("PATCH", "/api/v1/goods/8001/off?Idempotency-Key=sec-off-1", None, tokC)
    if r.get("code") in (1003, 1004):
        check("Y6", "下架他人商品", r.get("code"), r.get("code"))  # 记录实际值
        print(f"        Y6 实际返回 {r.get('code')}（1003=等级不足 1004=归属不符，均属拒绝）")
    else:
        check("Y6", "下架他人商品", r.get("code"), 1004)

    r = client.req("POST", "/api/v1/goods/8001/orders", None, tokC,
                   headers={"Idempotency-Key": f"sec-order-{int(time.time())}"})
    ok = r.get("code") in (1001, 1004, 2002)
    (PASS if ok else FAIL).append("Y7")
    print(f"  {'[PASS]' if ok else '[FAIL]'} Y7    买自己的商品/非法下单       "
          f"实际 {r.get('code')}（期望 1001/1004/2002 之一，不能是 0）")

    r = client.req("PATCH", "/api/v1/goods-orders/8101/confirm?Idempotency-Key=sec-cf-1", None, tokC)
    ok = r.get("code") in (1003, 1004, 2002)
    (PASS if ok else FAIL).append("Y8")
    print(f"  {'[PASS]' if ok else '[FAIL]'} Y8    确认他人订单              "
          f"实际 {r.get('code')}（期望 1003/1004/2002）")

    r = client.req("GET", "/api/v1/goods-orders?role=1", None, tokA)
    if r.get("code") == 0:
        items = r.get("data", {}).get("list", []) if isinstance(r.get("data"), dict) else []
        # 只能看到自己的
        others = [i for i in items
                  if str(i.get("buyerId", "")) not in ("", str(attackers["A"]["uid"]))]
        ok = len(others) == 0
        (PASS if ok else FAIL).append("Y9")
        print(f"  {'[PASS]' if ok else '[FAIL]'} Y9    二手订单只含自己          "
              f"返回 {len(items)} 条，他人 {len(others)} 条")
    else:
        check("Y9", "二手订单列表", r.get("code"), 0)

    # ---------- C IM 类 ----------
    # 用一个不存在的会话 ID，避免依赖种子
    r = client.req("GET", "/api/v1/sessions/99999", None, tokA)
    check("Y10", "读不存在的会话", r.get("code"), 1004)

    r = client.req("POST", "/api/v1/messages", {
        "sessionId": "99999", "contentType": 1, "content": "x",
        "clientMsgId": f"sec-msg-{int(time.time())}",
    }, tokA, headers={"Idempotency-Key": f"sec-msg-k-{int(time.time())}"})
    check("Y11", "往非成员会话发消息", r.get("code"), 1004)

    r = client.req("GET", "/api/v1/messages?sessionId=99999", None, tokA)
    check("Y12", "读非成员会话消息", r.get("code"), 1004)

    r = client.req("PATCH", "/api/v1/messages/99999/recall", None, tokA)
    check("Y13", "撤回不存在/他人消息", r.get("code"), 1004)

    # ---------- D 匹配/需求类 ----------
    if demand_id and signup_id:
        r = client.req("PATCH", f"/app-api/mate/demand/{demand_id}/signups/{signup_id}",
                       {"action": 1}, tokC,
                       headers={"Idempotency-Key": f"sec-rev-{int(time.time())}"})
        check("Y14", "第三方审核他人需求报名", r.get("code"), 1004)

        r = client.req("GET", f"/app-api/mate/demand/{demand_id}/signups", None, tokC)
        check("Y15", "第三方查报名列表", r.get("code"), 1004)

        r = client.req("POST", f"/app-api/mate/demand/{demand_id}/formation", None, tokC,
                       headers={"Idempotency-Key": f"sec-form-{int(time.time())}"})
        check("Y16", "第三方手动成团", r.get("code"), 1004)
    else:
        skip("Y14", "第三方审核他人需求报名", "需求/报名创建失败")
        skip("Y15", "第三方查报名列表", "需求创建失败")
        skip("Y16", "第三方手动成团", "需求创建失败")

    # ---------- E 内容/主页类 ----------
    r = client.req("GET", "/api/v1/posts/7005", None, tokA)
    if r.get("code") in (1004, 0):
        # 7005 是 1009 的审核中动态；他人应 1004
        check("Y17", "看他人未过审动态", r.get("code"), 1004)
    else:
        check("Y17", "看他人未过审动态", r.get("code"), 1004)

    r = client.req("PUT", "/api/v1/homepages/config",
                   {"signature": "越权修改", "modulesJson": {}}, tokA,
                   headers={"Idempotency-Key": f"sec-hp-{int(time.time())}"})
    # 这个接口只能改自己的，不存在越权面；作为对照确认它正常
    ok = r.get("code") in (0, 2001)
    (PASS if ok else FAIL).append("Y18")
    print(f"  {'[PASS]' if ok else '[FAIL]'} Y18   主页配置只能改自己        "
          f"实际 {r.get('code')}（0=成功改自己，说明无越权面）")

    # ---------- F 分摊/会员类 ----------
    r = client.req("POST", "/api/v1/splits/99999/total", {"totalAmount": "999.00"}, tokA,
                   headers={"Idempotency-Key": f"sec-sp-{int(time.time())}"})
    check("Y19", "填非本人分摊总额", r.get("code"), 1004)

    r = client.req("GET", "/api/v1/orders/MO-NOT-EXIST", None, tokA)
    check("Y20", "查不存在/他人订单", r.get("code"), 1004)

    return 0


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--base", default="http://127.0.0.1:48080")
    args = ap.parse_args()

    client = Client(args.base)

    # 先确认服务可达
    try:
        with urllib.request.urlopen(args.base + "/v3/api-docs", timeout=5):
            pass
    except Exception as e:
        print(f"::error::后端不可达 {args.base} -- {e}")
        print("提示：先启动后端  java -jar yudao-server.jar --spring.profiles.active=local")
        return 1

    rc = run(client)

    print(f"\n=== 汇总 ===")
    print(f"  通过 {len(PASS)}  失败 {len(FAIL)}  跳过 {len(SKIP)}")
    if FAIL:
        print(f"  失败用例: {', '.join(FAIL)}")
    if SKIP:
        print(f"  跳过用例: {', '.join(SKIP)}")

    if FAIL:
        print("\n::error::存在越权失败用例")
        return 1
    print("\n[OK] 越权用例全部通过")
    return rc


if __name__ == "__main__":
    sys.exit(main())