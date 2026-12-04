#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
种子数据工具：reset / status / verify

对应规划要求的 `POST /mock/seed/reset`。
之所以先用脚本而不是加 HTTP 端点：端点要改后端代码（我的职责范围外），
而回归测试现在就需要「可重复的初始数据」。脚本能满足，且不依赖服务。

用法：
    # 重置（灌入种子数据）
    python scripts/seed.py reset

    # 查看当前数据量
    python scripts/seed.py status

    # 校验状态覆盖是否完整
    python scripts/seed.py verify

环境变量（或命令行）：
    SEED_MYSQL_HOST     默认 127.0.0.1
    SEED_MYSQL_PORT     默认 3307
    SEED_MYSQL_USER     默认 root
    SEED_MYSQL_PASSWORD 默认空
    SEED_MYSQL_DB       默认 ruoyi-vue-pro
"""
import argparse
import os
import shutil
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SEED_SQL = ROOT / "ruoyi-vue-pro/sql/mate/V2__seed.sql"
CONTAINER = "mida-dev-mysql-1"

DEFAULTS = {
    "host": os.getenv("SEED_MYSQL_HOST", "127.0.0.1"),
    "port": os.getenv("SEED_MYSQL_PORT", "3307"),
    "user": os.getenv("SEED_MYSQL_USER", "root"),
    "password": os.getenv("SEED_MYSQL_PASSWORD", ""),
    "db": os.getenv("SEED_MYSQL_DB", "ruoyi-vue-pro"),
}

# 期望行数（与 V2__seed.sql 保持一致；改种子数据要同步改这里）
EXPECTED = {
    "sys_user": 30,
    "auth_record": 13,
    "wallet_account": 30,
    "mate_demand": 10,
    "mate_signup": 16,
    "mate_like": 4,
    "mate_match": 4,
    "im_session": 5,
    "im_session_member": 15,
    "im_message": 22,
    "im_blacklist": 1,
    "notify_record": 4,
    "wallet_transfer": 10,
    "wallet_flow": 12,
    "trade_split_order": 5,
    "member_order": 8,
    "member_benefit": 10,
    "trade_pay_notify": 4,
    "recon_diff": 3,
    "moment_post": 10,
    "moment_attachment": 4,
    "moment_like": 5,
    "moment_comment": 5,
    "moment_collect": 3,
    "user_follow": 4,
    "homepage_config": 2,
    "risk_report": 5,
    "risk_event": 8,
    "risk_blacklist": 3,
    "goods_category": 4,
    "goods_item": 8,
    "goods_order": 4,
}


def log(msg):
    print(msg, flush=True)


def use_container() -> bool:
    """优先走 docker exec，省去本机装 mysql 客户端。"""
    if not shutil.which("docker"):
        return False
    try:
        r = subprocess.run(
            ["docker", "inspect", "--format", "{{.State.Running}}", CONTAINER],
            capture_output=True, text=True, timeout=15,
        )
        return r.returncode == 0 and r.stdout.strip() == "true"
    except Exception:
        return False


def run_sql(sql: str, container: bool, opts: dict, database: str | None = None):
    """执行 SQL，返回 (ok, stdout, stderr)。"""
    db = database if database is not None else opts["db"]
    if container:
        cmd = ["docker", "exec", "-i", CONTAINER, "mysql",
               "-u", opts["user"], "--default-character-set=utf8mb4", "-N"]
        if opts["password"]:
            cmd.append(f"-p{opts['password']}")
        if db:
            cmd.append(db)
        proc = subprocess.run(cmd, input=sql, capture_output=True, text=True,
                              encoding="utf-8", errors="replace")
    else:
        cmd = ["mysql", "-h", opts["host"], "-P", str(opts["port"]),
               "-u", opts["user"], "--default-character-set=utf8mb4", "-N"]
        if opts["password"]:
            cmd.append(f"-p{opts['password']}")
        if db:
            cmd.append(db)
        proc = subprocess.run(cmd, input=sql, capture_output=True, text=True,
                              encoding="utf-8", errors="replace")
    return proc.returncode == 0, proc.stdout, proc.stderr


def preflight(container: bool, opts: dict):
    """确认数据库可连、表已建。"""
    ok, out, err = run_sql("SELECT 1;", container, opts)
    if not ok:
        hint = (f"docker 容器 {CONTAINER} 未运行" if container is False else "MySQL 连接失败")
        log(f"::error::{hint}")
        log(f"  {err.strip()[:300]}")
        log("提示：先执行 docker compose -f ruoyi-vue-pro/script/docker-compose/"
            "docker-compose-dev.yml up -d")
        return False

    ok, out, err = run_sql(
        "SELECT COUNT(*) FROM information_schema.tables "
        f"WHERE table_schema='{opts['db']}';", container, opts, database=None)
    if not ok:
        log(f"::error::查询表数失败: {err.strip()[:200]}")
        return False
    n = int(out.strip().splitlines()[-1]) if out.strip() else 0
    if n < 91:
        log(f"::error::表不完整：当前 {n} 张，期望 91 张")
        log("提示：容器数据卷需要重新初始化 → docker compose down -v 后再 up -d")
        return False
    log(f"数据库连接正常，{n} 张表")
    return True


def cmd_reset(args):
    container = use_container()
    opts = dict(DEFAULTS, host=args.host, port=args.port, user=args.user,
                password=args.password, db=args.db)

    if not SEED_SQL.exists():
        log(f"::error::找不到 {SEED_SQL}")
        return 1
    if not preflight(container, opts):
        return 1

    sql = SEED_SQL.read_text(encoding="utf-8")
    log(f"执行 {SEED_SQL.name}（{len(sql)} 字符）...")

    ok, out, err = run_sql(sql, container, opts)
    if not ok:
        log("::error::种子数据执行失败")
        log(err.strip()[:2000])
        return 1

    log("执行成功，核对行数：")
    return check_counts(container, opts, strict=True)


def build_count_sql() -> str:
    parts = [
        f"SELECT '{t}', COUNT(*) FROM `{t}`"
        for t in EXPECTED
    ]
    return " UNION ALL ".join(parts) + ";"


def check_counts(container: bool, opts: dict, strict: bool = False) -> int:
    ok, out, err = run_sql(build_count_sql(), container, opts)
    if not ok:
        log(f"::error::统计失败: {err.strip()[:300]}")
        return 1

    actual = {}
    for line in out.strip().splitlines():
        if "\t" not in line:
            continue
        name, cnt = line.split("\t", 1)
        name, cnt = name.strip(), cnt.strip()
        # mysql 客户端可能打表头（如 "sys_user  COUNT(*)"），跳过非数字行
        if not cnt.isdigit():
            continue
        actual[name] = int(cnt)

    bad = []
    for t, exp in EXPECTED.items():
        got = actual.get(t, 0)
        flag = "OK " if got == exp else "BAD"
        if got != exp:
            bad.append(f"{t}: 期望 {exp}，实际 {got}")
        if not strict:
            log(f"  [{flag}] {t:<20} {got:>4} / {exp}")

    total = sum(actual.values())
    log(f"  合计 {total} 行")

    if bad:
        log(f"::error::{len(bad)} 张表行数不符：")
        for b in bad:
            log(f"  ✗ {b}")
        log("（若刚改过种子数据，记得同步 scripts/seed.py 的 EXPECTED）")
        return 1
    log("[OK] 行数与预期一致")
    return 0


def cmd_status(args):
    container = use_container()
    opts = dict(DEFAULTS, host=args.host, port=args.port, user=args.user,
                password=args.password, db=args.db)
    log(f"数据源：{'docker 容器 ' + CONTAINER if container else opts['host'] + ':' + str(opts['port'])}")
    return check_counts(container, opts, strict=False)


def cmd_verify(args):
    """校验状态覆盖是否完整（与 check_seed.py 互补：这里查真实库）。"""
    container = use_container()
    opts = dict(DEFAULTS, host=args.host, port=args.port, user=args.user,
                password=args.password, db=args.db)

    checks = [
        ("sys_user", "auth_level", "SELECT auth_level, COUNT(*) FROM sys_user GROUP BY auth_level;", 3),
        ("sys_user", "status", "SELECT status, COUNT(*) FROM sys_user GROUP BY status;", 3),
        ("mate_demand", "status", "SELECT status, COUNT(*) FROM mate_demand GROUP BY status;", 7),
        ("mate_signup", "audit_status", "SELECT audit_status, COUNT(*) FROM mate_signup GROUP BY audit_status;", 4),
        ("wallet_transfer", "status", "SELECT status, COUNT(*) FROM wallet_transfer GROUP BY status;", 5),
        ("trade_split_order", "status", "SELECT status, COUNT(*) FROM trade_split_order GROUP BY status;", 5),
        ("member_order", "status", "SELECT status, COUNT(*) FROM member_order GROUP BY status;", 6),
        ("moment_post", "audit_status", "SELECT audit_status, COUNT(*) FROM moment_post GROUP BY audit_status;", 4),
        ("risk_report", "status", "SELECT status, COUNT(*) FROM risk_report GROUP BY status;", 4),
        ("goods_item", "status", "SELECT status, COUNT(*) FROM goods_item GROUP BY status;", 4),
        ("goods_order", "status", "SELECT status, COUNT(*) FROM goods_order GROUP BY status;", 3),
    ]

    fail = 0
    for table, col, sql, expect in checks:
        ok, out, err = run_sql(sql, container, opts)
        if not ok:
            log(f"  [ERR] {table}.{col}: {err.strip()[:120]}")
            fail += 1
            continue
        vals = [l.split("\t") for l in out.strip().splitlines() if "\t" in l]
        n = len(vals)
        mark = "OK " if n >= expect else "BAD"
        if n < expect:
            fail += 1
        detail = ", ".join(f"{v[0]}×{v[1]}" for v in vals)
        log(f"  [{mark}] {table}.{col:<14} {n}/{expect} 种  ({detail})")

    if fail:
        log(f"::error::{fail} 项状态覆盖不足")
        return 1
    log("[OK] 状态覆盖完整")
    return 0


def main():
    ap = argparse.ArgumentParser(description="觅搭种子数据工具")
    ap.add_argument("action", choices=["reset", "status", "verify"])
    ap.add_argument("--host", default=DEFAULTS["host"])
    ap.add_argument("--port", default=DEFAULTS["port"])
    ap.add_argument("--user", default=DEFAULTS["user"])
    ap.add_argument("--password", default=DEFAULTS["password"])
    ap.add_argument("--db", default=DEFAULTS["db"])
    args = ap.parse_args()

    return {"reset": cmd_reset, "status": cmd_status, "verify": cmd_verify}[args.action](args)


if __name__ == "__main__":
    sys.exit(main())
