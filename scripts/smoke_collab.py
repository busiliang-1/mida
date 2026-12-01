# -*- coding: utf-8 -*-
"""本轮新增能力冒烟：用户搜索/关注互关、群聊管理、信用分、支付密码冻结。

与 e2e_backend_b.py 的区别：那个是"接口全覆盖"回归，这个是"这轮改动的业务闭环"验证，
只挑新逻辑和容易被写错的边界跑，跑完直接看 PASS/FAIL 列表。
"""
import json
import os
import random
import sys
import time
import urllib.error
import urllib.parse
import urllib.request

BASE = os.environ.get("MIDA_BASE", "http://127.0.0.1:48080")
SMS_CODE = "123456"
PAY_PASSWORD = "246810"
PASS, FAIL = [], []


def req(method, path, body=None, token=None, idem=True):
    headers = {"Content-Type": "application/json", "tenant-id": "1"}
    if idem:
        headers["Idempotency-Key"] = "%s-%d-%d" % (method, int(time.time() * 1000), random.randint(0, 999))
    if token:
        headers["Authorization"] = "Bearer " + token
    data = json.dumps(body).encode() if body is not None else None
    request = urllib.request.Request(BASE + path, data=data, method=method, headers=headers)
    try:
        return json.loads(urllib.request.urlopen(request, timeout=20).read().decode())
    except urllib.error.HTTPError as e:
        try:
            return json.loads(e.read().decode())
        except Exception:
            return {"code": -1, "msg": "HTTP %s" % e.code}
    except Exception as e:
        return {"code": -1, "msg": str(e)}


def check(name, ok, detail=None):
    (PASS if ok else FAIL).append(name)
    print(("  PASS  " if ok else "  FAIL  ") + name + ("" if ok else "\n        -> %s" % (detail,)))


def rand_phone():
    return "133" + "".join(random.choice("0123456789") for _ in range(8))


def rand_id_card():
    return "110101%d%02d%02d%04d" % (2000 + random.randint(0, 4), random.randint(1, 12),
                                     random.randint(1, 28), random.randint(0, 9999))


def new_user(nick):
    phone = rand_phone()
    req("POST", "/api/v1/auth/sms-codes", {"phone": phone})
    reg = req("POST", "/api/v1/auth/registrations", {"phone": phone, "code": SMS_CODE, "nickname": nick})
    login = req("POST", "/api/v1/auth/sessions", {"phone": phone, "code": SMS_CODE})
    token = (login.get("data") or {}).get("accessToken")
    if not token:
        print("登录失败", login)
        sys.exit(2)
    req("POST", "/api/v1/auth/verifications",
        {"authType": 1, "realName": "测试" + nick, "idCard": rand_id_card(),
         "materialDigest": "%032x" % random.getrandbits(128)}, token)
    return {"uid": str(reg.get("data")), "token": token, "nick": nick}


def main():
    print("=== 用户搜索 / 关注互关 ===")
    a = new_user("甲%s" % random.randint(100, 999))
    b = new_user("乙%s" % random.randint(100, 999))
    c = new_user("丙%s" % random.randint(100, 999))

    found = req("GET", "/api/v1/users/search?keyword=" + urllib.parse.quote(b["nick"]), token=a["token"])
    ids = [str(x.get("userId")) for x in (found.get("data") or {}).get("list", [])]
    check("按昵称搜到对方账号", found.get("code") == 0 and b["uid"] in ids, found)

    by_id = req("GET", "/api/v1/users/search?keyword=" + b["uid"], token=a["token"])
    check("按用户 ID 精确搜到对方", any(str(x.get("userId")) == b["uid"]
                                       for x in (by_id.get("data") or {}).get("list", [])), by_id)

    req("POST", "/api/v1/users/%s/follows" % b["uid"], None, a["token"])
    card1 = req("GET", "/api/v1/users/%s/card" % b["uid"], None, a["token"])
    check("单向关注：following=true / mutual=false",
          (card1.get("data") or {}).get("following") is True and (card1.get("data") or {}).get("mutual") is False,
          card1)

    req("POST", "/api/v1/users/%s/follows" % a["uid"], None, b["token"])
    card2 = req("GET", "/api/v1/users/%s/card" % b["uid"], None, a["token"])
    check("互相关注后 mutual=true（成为搭子）", (card2.get("data") or {}).get("mutual") is True, card2)

    fans = req("GET", "/api/v1/users/followers", None, b["token"])
    check("粉丝列表里有甲方", any(str(x.get("userId")) == a["uid"]
                                 for x in (fans.get("data") or {}).get("list", [])), fans)

    print("\n=== 群聊管理 ===")
    grp = req("POST", "/api/v1/sessions/groups", {"name": "冒烟测试群", "memberIds": [int(b["uid"])]}, a["token"])
    sid = (grp.get("data") or {}).get("sessionId")
    check("建群成功且类型为群聊", grp.get("code") == 0 and (grp.get("data") or {}).get("type") == 2, grp)

    detail = req("GET", "/api/v1/sessions/%s" % sid, None, a["token"])
    roles = {str(m.get("userId")): m.get("role") for m in (detail.get("data") or {}).get("members", [])}
    check("建群者为群主(role=1)，被拉的人 role=0",
          roles.get(a["uid"]) == 1 and roles.get(b["uid"]) == 0, roles)

    add = req("POST", "/api/v1/sessions/%s/members" % sid, {"userIds": [int(c["uid"])]}, a["token"])
    check("拉第三个人进群，成员数变 3",
          add.get("code") == 0 and (add.get("data") or {}).get("memberCount") == 3, add)

    dup = req("POST", "/api/v1/sessions/%s/members" % sid, {"userIds": [int(c["uid"])]}, a["token"])
    check("重复拉同一个人不报错、不重复计数", dup.get("code") == 0 and (dup.get("data") or {}).get("added") == 0, dup)

    kick_by_member = req("DELETE", "/api/v1/sessions/%s/members/%s" % (sid, c["uid"]), None, b["token"])
    check("非群主踢人被拒(1004)", kick_by_member.get("code") == 1004, kick_by_member)

    kick = req("DELETE", "/api/v1/sessions/%s/members/%s" % (sid, c["uid"]), None, a["token"])
    check("群主踢人成功，成员数回到 2",
          kick.get("code") == 0 and (kick.get("data") or {}).get("memberCount") == 2, kick)

    kicked_view = req("GET", "/api/v1/sessions/%s" % sid, None, c["token"])
    check("被踢的人看不到该群(1004)", kicked_view.get("code") == 1004, kicked_view)

    rename = req("PUT", "/api/v1/sessions/%s" % sid, {"name": "改名后的群"}, a["token"])
    detail2 = req("GET", "/api/v1/sessions/%s" % sid, None, a["token"])
    check("群主改群名生效",
          rename.get("code") == 0 and (detail2.get("data") or {}).get("session", {}).get("name") == "改名后的群",
          detail2)

    rename_bad = req("PUT", "/api/v1/sessions/%s" % sid, {"name": "一"}, a["token"])
    check("群名太短被拒", rename_bad.get("code") != 0, rename_bad)

    print("\n=== 会话列表：谁发的 / 陌生人 ===")
    single = req("POST", "/api/v1/sessions", {"targetId": int(b["uid"])}, a["token"])
    single_id = (single.get("data") or {}).get("sessionId")
    req("POST", "/api/v1/messages",
        {"sessionId": single_id, "contentType": 1, "content": "列表展示验证",
         "clientMsgId": "c%d" % random.getrandbits(48)}, a["token"])
    sessions = req("GET", "/api/v1/sessions?size=50", None, b["token"])
    row = next((x for x in (sessions.get("data") or {}).get("list", [])
                if str(x.get("sessionId")) == str(single_id)), None)
    check("会话列表带发送者昵称与最后一条内容",
          row and row.get("lastSenderNickname") and row.get("lastContent") == "列表展示验证", row)
    check("互关的单聊不标陌生人", row and row.get("stranger") is False, row and row.get("stranger"))

    stranger_single = req("POST", "/api/v1/sessions", {"targetId": int(c["uid"])}, b["token"])
    stranger_id = (stranger_single.get("data") or {}).get("sessionId")
    req("POST", "/api/v1/messages",
        {"sessionId": stranger_id, "contentType": 1, "content": "陌生人打招呼",
         "clientMsgId": "c%d" % random.getrandbits(48)}, b["token"])
    sessions2 = req("GET", "/api/v1/sessions?size=50", None, c["token"])
    row2 = next((x for x in (sessions2.get("data") or {}).get("list", [])
                 if str(x.get("sessionId")) == str(stranger_id)), None)
    check("未互关的单聊被标陌生人", row2 and row2.get("stranger") is True, row2)

    print("\n=== 信用分 ===")
    credit0 = req("GET", "/api/v1/users/credit", None, a["token"])
    score0 = (credit0.get("data") or {}).get("score")
    check("实名用户信用分 600 起", score0 == 600, credit0.get("data"))
    check("信用分返回等级与规则说明",
          (credit0.get("data") or {}).get("level") and len((credit0.get("data") or {}).get("rules") or []) >= 5,
          credit0.get("data"))

    print("\n=== 支付密码：连续 5 次错误冻结 ===")
    set_pwd = req("POST", "/api/v1/auth/pay-password", {"newPayPassword": PAY_PASSWORD}, a["token"])
    check("设置 6 位支付密码", set_pwd.get("code") == 0, set_pwd)

    codes = []
    for i in range(5):
        r = req("POST", "/api/v1/wallet/recharges", {"amount": 1.00, "payPassword": "000000"}, a["token"])
        codes.append(r.get("code"))
    check("前 4 次密码错误返回 5003", codes[:4] == [5003, 5003, 5003, 5003], codes)
    check("第 5 次触发冻结返回 5006", codes[4] == 5006, codes)

    after_freeze = req("POST", "/api/v1/wallet/recharges",
                       {"amount": 1.00, "payPassword": PAY_PASSWORD}, a["token"])
    check("冻结期内即使密码正确也被拒(5006)", after_freeze.get("code") == 5006, after_freeze)

    state = req("GET", "/api/v1/auth/pay-password", None, a["token"])
    check("状态接口返回冻结剩余秒数",
          (state.get("data") or {}).get("frozen") is True and (state.get("data") or {}).get("freezeSeconds") > 3000,
          state)

    credit1 = req("GET", "/api/v1/users/credit", None, a["token"])
    check("冻结同时扣 10 信用分", (credit1.get("data") or {}).get("score") == score0 - 10, credit1.get("data"))
    logs = (credit1.get("data") or {}).get("logs") or []
    check("扣分写入明细且原因可读",
          logs and logs[0].get("delta") == -10 and "冻结" in (logs[0].get("reason") or ""), logs[:1])

    print("\n=== 解散群聊 ===")
    dissolve = req("DELETE", "/api/v1/sessions/%s" % sid, None, a["token"])
    check("群主解散群成功", dissolve.get("code") == 0, dissolve)
    gone = req("GET", "/api/v1/sessions/%s" % sid, None, b["token"])
    check("解散后成员查不到该群", gone.get("code") != 0, gone)

    print("\n" + "=" * 46)
    print("通过 %d 项，失败 %d 项" % (len(PASS), len(FAIL)))
    if FAIL:
        print("失败项：" + "、".join(FAIL))
        sys.exit(1)
    print("全部通过")


if __name__ == "__main__":
    main()
