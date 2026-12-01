# -*- coding: utf-8 -*-
"""觅搭 M1/M2/M6 端到端验证（统一 /api/v1 路径 + 幂等键版）。"""
import json, time, uuid, random, urllib.request, urllib.error, sys, datetime

BASE = "http://127.0.0.1:48080"
PASS, FAIL = [], []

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
    login = req("POST", "/api/v1/auth/sessions", {"phone": phone, "code": "123456"})
    assert login.get("code") == 0, login
    tok = login["data"]["accessToken"]
    if reg.get("code") == 1001003:          # 手机号已注册：复用已有账号，脚本可重复执行
        prof = req("GET", "/api/v1/auth/profile", token=tok)
        return prof["data"]["userId"], tok
    assert reg.get("code") == 0, reg
    return reg["data"], tok

# 每次跑都换一批新数据：固定手机号/学籍报告号会让第二次执行撞"已注册/已绑定/已点赞"，
# 结果就是第一遍能过、第二遍必红，最后没人再信这个脚本。
RUN = str(int(time.time()))[-6:] + str(random.randint(100, 999))
PHONE_A = "138" + "".join(random.choice("0123456789") for _ in range(8))
PHONE_B = "139" + "".join(random.choice("0123456789") for _ in range(8))
REPORT_NO = "REPORT-%s" % RUN
# 身份证必须是 18 位（6 位地区 + 8 位生日 + 4 位顺序），否则后端参数校验直接 1001
def make_id_card(year):
    return "110101" + "%d%02d%02d" % (year, random.randint(1, 12), random.randint(1, 28)) \
        + "%04d" % random.randint(0, 9999)

ID_CARD_A = make_id_card(2000)
ID_CARD_B = make_id_card(2001)

print("=== 等待服务器 ==="); admin_token = wait_server(); print("就绪")

print("\n=== M1 认证 ===")
uidA, tokA = register_login(PHONE_A, "甲同学")
uidB, tokB = register_login(PHONE_B, "乙同学")
check("注册+登录两用户", uidA and uidB and tokA and tokB, f"A={uidA} B={uidB}")
vA = req("POST", "/api/v1/auth/verifications", {"authType": 1, "realName": "张三", "idCard": ID_CARD_A, "materialDigest": uuid.uuid4().hex}, tokA, idem=True)
check("A实名L2自动通过", vA.get("code") == 0, vA)
profA = req("GET", "/api/v1/auth/profile", token=tokA)
check("A升L2", profA.get("data", {}).get("authLevel") == 2, profA.get("data"))
req("POST", "/api/v1/auth/verifications", {"authType": 1, "realName": "李四", "idCard": ID_CARD_B, "materialDigest": uuid.uuid4().hex}, tokB, idem=True)
vS = req("POST", "/api/v1/auth/verifications", {"authType": 2, "reportNo": REPORT_NO, "materialDigest": "s" + uuid.uuid4().hex}, tokA, idem=True)
check("A学校认证转人工", vS.get("code") == 0, vS)
schoolRecordId = vS.get("data")
prog = req("GET", f"/api/v1/auth/verifications/{schoolRecordId}", token=tokA)
check("认证进度查询接口", prog.get("code") == 0 and prog.get("data", {}).get("verifyResult") == 3, prog)
vDup = req("POST", "/api/v1/auth/verifications", {"authType": 2, "reportNo": REPORT_NO, "materialDigest": "x" + uuid.uuid4().hex}, tokB, idem=True)
check("重复报告编号被拒", vDup.get("code") == 2002001, vDup)

print("\n=== M2 需求/报名/成团 ===")
start = (datetime.datetime.now() + datetime.timedelta(hours=2)).strftime("%Y-%m-%dT%H:%M:%S")
d = req("POST", "/api/v1/demands", {"title": "周五羽毛球缺2人", "activityType": "运动", "startTime": start, "locationName": "校体育馆", "cityCode": "110100", "needCount": 2, "longitude": 116.40, "latitude": 39.90, "authLimit": 2, "feeMode": 1}, tokA, idem=True)
check("A发需求", d.get("code") == 0, d)
demandId = d.get("data")
# 需求发布后进入"审核中"，须 A1 后台审核通过才可在广场招募（cxy418 33ddbc7 起的流程）
rvA = req("PUT", "/admin-api/mate/demand/review", {"demandId": demandId, "action": 1}, admin_token)
check("后台审核需求通过", rvA.get("code") == 0, rvA)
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
profA2 = req("GET", "/api/v1/auth/profile", token=tokA)
check("A升L3", profA2.get("data", {}).get("authLevel") == 3, profA2.get("data"))

print("\n========== 结果 ==========")
print(f"通过 {len(PASS)} / 失败 {len(FAIL)}")
if FAIL:
    print("失败项:", FAIL); sys.exit(1)
print("全部业务闭环验证通过 ✅")
