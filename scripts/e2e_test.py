# -*- coding: utf-8 -*-
"""觅搭 M1/M2/M6 端到端验证（统一 /api/v1 路径 + 幂等键版）。"""
import json, time, uuid, urllib.request, urllib.error, sys, datetime

BASE = "http://127.0.0.1:48080"
PASS, FAIL = [], []

def new_phone():
    return "13" + f"{int(uuid.uuid4().hex[:9], 16):09d}"

phoneA, phoneB, phoneC, phoneD = new_phone(), new_phone(), new_phone(), new_phone()

def new_idcard():
    return "11010120000101" + f"{int(uuid.uuid4().hex[:4], 16) % 10000:04d}"

idCardA, idCardB = new_idcard(), new_idcard()
reportNo = "REPORT-" + uuid.uuid4().hex[:12].upper()

def req(method, path, body=None, token=None, idem=False, headers=None):
    r = urllib.request.Request(BASE + path, data=json.dumps(body).encode() if body is not None else None, method=method)
    r.add_header("Content-Type", "application/json")
    r.add_header("tenant-id", "1")
    if token: r.add_header("Authorization", "Bearer " + token)
    if idem: r.add_header("Idempotency-Key", uuid.uuid4().hex)
    for k, v in (headers or {}).items(): r.add_header(k, v)
    try:
        with urllib.request.urlopen(r, timeout=15) as resp:
            return json.loads(resp.read().decode())
    except urllib.error.HTTPError as e:
        return json.loads(e.read().decode())

def check(name, cond, detail=""):
    (PASS if cond else FAIL).append(name)
    print(("  [PASS] " if cond else "  [FAIL] ") + name + (("  -> " + str(detail)) if detail else ""))

def wait_server():
    for _ in range(40):
        try:
            r = req("POST", "/admin-api/system/auth/login", {"username": "admin", "password": "admin123"})
            if r.get("code") == 0: return r["data"]["accessToken"]
        except Exception: pass
        time.sleep(3)
    print("服务器未就绪"); sys.exit(1)

def register_login(phone, nickname):
    req("POST", "/api/v1/auth/sms-codes", {"phone": phone})
    reg = req("POST", "/api/v1/auth/registrations", {"phone": phone, "code": "123456", "nickname": nickname}, idem=True)
    assert reg.get("code") == 0, reg
    uid = reg["data"]
    login = req("POST", "/api/v1/auth/sessions", {"phone": phone, "code": "123456"})
    assert login.get("code") == 0, login
    return uid, login["data"]["accessToken"]

print("=== 等待服务器 ==="); admin_token = wait_server(); print("就绪")

print("\n=== M1 认证 ===")
uidA, tokA = register_login(phoneA, "甲同学")
uidB, tokB = register_login(phoneB, "乙同学")
check("注册+登录两用户", uidA and uidB and tokA and tokB, f"A={uidA} B={uidB}")
vA = req("POST", "/api/v1/auth/verifications", {"authType": 1, "realName": "张三", "idCard": idCardA, "materialDigest": "dA"}, tokA, idem=True)
check("A实名L2自动通过", vA.get("code") == 0, vA)
profA = req("GET", "/api/v1/users/profile", token=tokA)
check("A升L2", profA.get("data", {}).get("authLevel") == 2, profA.get("data"))
req("POST", "/api/v1/auth/verifications", {"authType": 1, "realName": "李四", "idCard": idCardB, "materialDigest": "dB"}, tokB, idem=True)
vS = req("POST", "/api/v1/auth/verifications", {"authType": 2, "reportNo": reportNo, "materialDigest": "sA"}, tokA, idem=True)
check("A学校认证转人工", vS.get("code") == 0, vS)
schoolRecordId = vS.get("data")
prog = req("GET", f"/api/v1/auth/verifications/{schoolRecordId}", token=tokA)
check("认证进度查询接口", prog.get("code") == 0 and prog.get("data", {}).get("verifyResult") == 3, prog)
vDup = req("POST", "/api/v1/auth/verifications", {"authType": 2, "reportNo": reportNo, "materialDigest": "x"}, tokB, idem=True)
check("重复报告编号被拒", vDup.get("code") == 2002001, vDup)

print("\n=== M2 需求/报名/成团 ===")
start = (datetime.datetime.now() + datetime.timedelta(hours=2)).strftime("%Y-%m-%dT%H:%M:%S")
d = req("POST", "/api/v1/demands", {"title": "周五羽毛球缺2人", "activityType": "运动", "startTime": start, "locationName": "校体育馆", "cityCode": "110100", "needCount": 2, "longitude": 116.40, "latitude": 39.90, "authLimit": 2, "feeMode": 1}, tokA, idem=True)
check("A发需求", d.get("code") == 0, d)
demandId = d.get("data")
s = req("POST", f"/api/v1/demands/{demandId}/signups", {"message": "我来"}, tokB, idem=True)
check("B报名", s.get("code") == 0, s)
signupId = s.get("data")
sDup = req("POST", f"/api/v1/demands/{demandId}/signups", {"message": "再来"}, tokB, idem=True)
check("B重复报名被拒", sDup.get("code") == 2002004, sDup)
rv = req("PATCH", f"/api/v1/demands/{demandId}/signups/{signupId}", {"action": 1}, tokA)
check("A审核通过", rv.get("code") == 0, rv)
dg = req("GET", f"/api/v1/demands/{demandId}", token=tokA)
check("满员自动成团status=3", dg.get("data", {}).get("status") == 3, dg.get("data", {}).get("status"))
check("joinedCount=2", dg.get("data", {}).get("joinedCount") == 2, dg.get("data", {}).get("joinedCount"))
pg = req("GET", "/api/v1/demands?size=10", token=tokA)
check("需求广场游标分页", pg.get("code") == 0 and "list" in pg.get("data", {}) and "hasMore" in pg.get("data", {}), list(pg.get("data", {}).keys()))
sessA = req("GET", "/api/v1/sessions?size=50", token=tokA)
groupA = next((x for x in sessA.get("data", {}).get("list", []) if x.get("demandId") == demandId), None)
check("成团后自动建群", groupA is not None and groupA.get("memberCount") == 2, sessA)
signupsB = req("GET", f"/api/v1/demands/{demandId}/signups", token=tokB)
check("非发起者不可见报名列表", signupsB.get("code") == 1004, signupsB)

print("\n=== M2 附近/滑动 ===")
req("POST", "/api/v1/matches/location", {"longitude": 116.40, "latitude": 39.90, "cityCode": "110100"}, tokA)
req("POST", "/api/v1/matches/location", {"longitude": 116.41, "latitude": 39.91, "cityCode": "110100"}, tokB)
nb = req("GET", "/api/v1/matches/nearby?cityCode=110100&longitude=116.40&latitude=39.90&radius=5", token=tokA)
check("附近查到B", nb.get("code") == 0 and any(u["userId"] == uidB for u in nb.get("data", [])), nb)
sw1 = req("POST", "/api/v1/matches/swipes", {"targetId": uidB, "action": 1}, tokA)
check("A喜欢B未匹配", sw1.get("code") == 0 and sw1["data"]["matched"] is False, sw1)
sw2 = req("POST", "/api/v1/matches/swipes", {"targetId": uidA, "action": 1}, tokB)
check("B喜欢A双向匹配", sw2.get("code") == 0 and sw2["data"]["matched"] is True, sw2)

print("\n=== M6 举报/拉黑/风险/敏感词 ===")
rp = req("POST", "/api/v1/reports", {"targetType": 1, "targetId": uidA, "reason": 1}, tokB, idem=True)
check("B举报A", rp.get("code") == 0, rp)
reportId = rp.get("data")
rv2 = req("PUT", "/api/v1/admin/risk/report/review", {"reportId": reportId, "action": 1}, admin_token)
check("admin处置拉黑A", rv2.get("code") == 0, rv2)
sc = req("POST", "/api/v1/admin/risk/score", {"userId": uidA, "scene": 1, "amount": 10}, admin_token)
check("A拉黑后风险高/冻结", sc.get("data", {}).get("riskLevel") == 2 and sc["data"]["advice"] == 2, sc)
scB = req("POST", "/api/v1/admin/risk/score", {"userId": uidB, "scene": 1, "amount": 50}, admin_token)
check("B正常风险低", scB.get("data", {}).get("riskLevel") == 0, scB)
aw = req("POST", "/api/v1/admin/risk/audit/check", {"text": "想私下转账"}, admin_token)
check("敏感词命中", aw.get("data", {}).get("verdict") == "HIT", aw)
aw2 = req("POST", "/api/v1/admin/risk/audit/check", {"text": "周五打羽毛球"}, admin_token)
check("正常文本通过", aw2.get("data", {}).get("verdict") == "PASS", aw2)

print("\n=== 后台L3人工通过 ===")
ap = req("GET", "/api/v1/admin/auth-records/page?verifyResult=3", token=admin_token)
check("后台待人工队列(游标)", ap.get("code") == 0 and "list" in ap.get("data", {}), list(ap.get("data", {}).keys()))
ar = req("PUT", "/api/v1/admin/auth-records/review", {"recordId": schoolRecordId, "action": 1, "schoolId": 1}, admin_token)
check("admin通过A学校认证", ar.get("code") == 0, ar)
profA2 = req("GET", "/api/v1/users/profile", token=tokA)
check("A升L3", profA2.get("data", {}).get("authLevel") == 3, profA2.get("data"))

print("\n=== 严格测试 ===")
# 等级边界：L1 用户不能发需求
uidC, tokC = register_login(phoneC, "丙同学")
startC = (datetime.datetime.now() + datetime.timedelta(hours=2)).strftime("%Y-%m-%dT%H:%M:%S")
dC = req("POST", "/api/v1/demands", {"title": "L1越权发需求", "activityType": "运动", "startTime": startC, "locationName": "x", "cityCode": "110100", "needCount": 2}, tokC, idem=True)
check("L1发需求被拒(1003)", dC.get("code") == 1003, dC)

# 刷新令牌
loginA = req("POST", "/api/v1/auth/sessions", {"phone": phoneA, "code": "123456"})
rt = loginA["data"]["refreshToken"]
ref = req("POST", "/api/v1/auth/sessions/refresh", {"refreshToken": rt})
check("刷新令牌成功", ref.get("code") == 0 and ref.get("data", {}).get("accessToken"), ref)

# 改资料 + 验证
up = req("PUT", "/api/v1/users/profile", {"nickname": "甲改名"}, tokA)
check("改资料成功", up.get("code") == 0, up)
profNew = req("GET", "/api/v1/users/profile", token=tokA)
check("资料已更新", profNew.get("data", {}).get("nickname") == "甲改名", profNew.get("data"))

# 他人名片脱敏（不含手机号/信用分）
card = req("GET", f"/api/v1/users/{uidB}/card", token=tokA)
check("他人名片返回", card.get("code") == 0, card)
check("名片脱敏无phone/creditScore", "phone" not in card.get("data", {}) and "creditScore" not in card.get("data", {}), list(card.get("data", {}).keys()))

# 退出需求：B退出已成团需求 → 人数回退、状态回招募中
quit = req("DELETE", f"/api/v1/demands/{demandId}/participation", token=tokB)
check("B退出需求", quit.get("code") == 0, quit)
dgq = req("GET", f"/api/v1/demands/{demandId}", token=tokA)
check("退出后joinedCount回退1", dgq.get("data", {}).get("joinedCount") == 1, dgq.get("data", {}).get("joinedCount"))
check("退出后状态回招募中2", dgq.get("data", {}).get("status") == 2, dgq.get("data", {}).get("status"))
sessAfterQuit = req("GET", "/api/v1/sessions?size=50", token=tokA)
groupAfterQuit = next((x for x in sessAfterQuit.get("data", {}).get("list", []) if x.get("demandId") == demandId), None)
check("退出后群成员数同步为1", groupAfterQuit is not None and groupAfterQuit.get("memberCount") == 1, sessAfterQuit)
sessBAfterQuit = req("GET", "/api/v1/sessions?size=50", token=tokB)
check("退出者不再在群会话中", not any(x.get("demandId") == demandId for x in sessBAfterQuit.get("data", {}).get("list", [])), sessBAfterQuit)

# 匹配列表
ml = req("GET", "/api/v1/matches?size=10", token=tokA)
check("匹配列表游标", ml.get("code") == 0 and "list" in ml.get("data", {}) and len(ml["data"]["list"]) >= 1, ml.get("data", {}).keys())

# 幂等重复：固定键同参数注册两次，第二次被拒
fixedKey = "fixed-idem-key-" + uuid.uuid4().hex[:8]
req("POST", "/api/v1/auth/sms-codes", {"phone": phoneD})
r1 = req("POST", "/api/v1/auth/registrations", {"phone": phoneD, "code": "123456", "nickname": "丁"}, headers={"Idempotency-Key": fixedKey})
r2 = req("POST", "/api/v1/auth/registrations", {"phone": phoneD, "code": "123456", "nickname": "丁"}, headers={"Idempotency-Key": fixedKey})
check("幂等首次成功", r1.get("code") == 0, r1)
check("幂等同键同参重放首次结果", r2.get("code") == 0 and r2.get("data") == r1.get("data"), r2)

# 后台需求下架
off = req("PATCH", f"/api/v1/admin/demands/{demandId}/off", token=admin_token)
check("后台下架需求", off.get("code") == 0, off)
dgo = req("GET", f"/api/v1/demands/{demandId}", token=tokA)
check("下架后状态6", dgo.get("data", {}).get("status") == 6, dgo.get("data", {}).get("status"))

# 后台黑名单列表
bl = req("GET", "/api/v1/admin/risk/blacklists?size=10", token=admin_token)
check("黑名单列表含A", bl.get("code") == 0 and any(x.get("userId") == uidA for x in bl.get("data", {}).get("list", [])), bl.get("data", {}).keys())

# 后台配置更新
cfg = req("PUT", "/api/v1/admin/configs/test-key", {"value": "42", "remark": "测试"}, admin_token)
check("配置更新", cfg.get("code") == 0, cfg)
cfgl = req("GET", "/api/v1/admin/configs?size=10", token=admin_token)
check("配置列表含test-key", cfgl.get("code") == 0 and any(x.get("configKey") == "test-key" for x in cfgl.get("data", {}).get("list", [])), cfgl)

print("\n=== 后台用户管理(#73/#74) ===")
ul = req("GET", "/api/v1/admin/users?size=10", token=admin_token)
check("用户队列游标", ul.get("code") == 0 and "list" in ul.get("data", {}), ul.get("data", {}).keys() if ul.get("data") else ul)
check("用户队列脱敏无手机密文", ul.get("code") == 0 and all("phoneCipher" not in x and "phoneHash" not in x for x in ul["data"]["list"]), "masked")
ban = req("PATCH", f"/api/v1/admin/users/{uidC}/status", {"status": 2}, admin_token)
check("封禁C", ban.get("code") == 0, ban)
profC = req("GET", "/api/v1/users/profile", token=tokC)
check("封禁后既有令牌立即失效(401/1002)", profC.get("code") in (401, 1002), profC)
req("POST", "/api/v1/auth/sms-codes", {"phone": phoneC})
loginC = req("POST", "/api/v1/auth/sessions", {"phone": phoneC, "code": "123456"})
check("封禁后登录被拒(1004)", loginC.get("code") == 1004, loginC)
banDup = req("PATCH", f"/api/v1/admin/users/{uidC}/status", {"status": 2}, admin_token)
check("重复封禁幂等成功", banDup.get("code") == 0, banDup)
unban = req("PATCH", f"/api/v1/admin/users/{uidC}/status", {"status": 0}, admin_token)
check("解封C", unban.get("code") == 0, unban)
loginC2 = req("POST", "/api/v1/auth/sessions", {"phone": phoneC, "code": "123456"})
check("解封后登录恢复", loginC2.get("code") == 0 and loginC2.get("data", {}).get("accessToken"), loginC2)
badStatus = req("PATCH", f"/api/v1/admin/users/{uidC}/status", {"status": 9}, admin_token)
check("非法状态值被拒(1001)", badStatus.get("code") == 1001, badStatus)

print("\n========== 结果 ==========")
print(f"通过 {len(PASS)} / 失败 {len(FAIL)}")
if FAIL:
    print("失败项:", FAIL); sys.exit(1)
print("全部业务闭环验证通过")
