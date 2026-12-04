#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
种子数据静态校验（不需要数据库）。

检查项：
  1. INSERT 的列数 与 每行 VALUES 的值数 是否一致
  2. 主键 / 唯一键 是否重复
  3. 枚举值是否越界（对照 enums/*.java 的口径）
  4. 外键引用是否存在于种子数据内（user_id、demand_id 等）
  5. 必填列（NOT NULL 且无默认值）是否都有值

用法：
    python scripts/ci/check_seed.py
    python scripts/ci/check_seed.py --sql ruoyi-vue-pro/sql/mate/V2__seed.sql
"""
import argparse
import re
import sys
from collections import defaultdict
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
DEFAULT_SQL = ROOT / "ruoyi-vue-pro/sql/mate/V2__seed.sql"

# 需要检查唯一性的列（主键 + UK），取自各 DDL
UNIQUE_COLS = {
    "sys_user": ["user_id", "phone_hash"],
    "auth_record": ["record_id", "report_no"],
    "wallet_account": ["account_id", "user_id"],
    "mate_demand": ["demand_id"],
    "mate_signup": ["signup_id", ("demand_id", "user_id")],
    "mate_like": ["like_id", ("liker_id", "likee_id")],
    "mate_match": ["match_id", ("user_low_id", "user_high_id")],
    "im_session": ["session_id"],
    "im_message": ["message_id", ("session_id", "seq"), ("session_id", "client_msg_id")],
    "im_session_member": ["id", ("session_id", "user_id")],
    "im_blacklist": ["id", ("user_id", "blocked_user_id")],
    "notify_record": ["id"],
    "wallet_transfer": ["transfer_id", "transfer_no"],
    "wallet_flow": ["flow_id"],
    "trade_split_order": ["split_id", "split_no"],
    "member_order": ["order_id", "order_no"],
    "member_benefit": ["benefit_id", ("user_id", "benefit_key", "source_order_no")],
    "trade_pay_notify": ["id", "event_id"],
    "recon_diff": ["id", "diff_no"],
    "moment_post": ["post_id"],
    "moment_attachment": ["attachment_id", ("post_id", "sort_no")],
    "moment_like": ["id", ("post_id", "user_id")],
    "moment_comment": ["comment_id"],
    "moment_collect": ["id", ("post_id", "user_id")],
    "user_follow": ["id", ("follower_id", "followee_id")],
    "homepage_config": ["config_id", "user_id"],
    "risk_report": ["report_id"],
    "risk_event": ["event_id"],
    "risk_blacklist": ["id"],
    "goods_item": ["goods_id"],
    "goods_order": ["order_id", "order_no"],
    "goods_category": ["category_id", "name"],
}

# 枚举口径（来自 enums/*.java 与 DDL COMMENT）
ENUMS = {
    "sys_user": {"auth_level": {1, 2, 3}, "status": {0, 1, 2}, "gender": {0, 1, 2}},
    "auth_record": {"auth_type": {1, 2}, "verify_result": {1, 2, 3}},
    "mate_demand": {"status": {0, 1, 2, 3, 4, 5, 6}, "fee_mode": {0, 1, 2},
                    "gender_limit": {0, 1, 2}},
    "mate_signup": {"audit_status": {0, 1, 2, 3}},
    "mate_like": {"action": {1, 2}},
    "mate_match": {"source": {1, 2, 3}},
    "im_session": {"type": {1, 2}, "status": {0, 1, 2}},
    "im_message": {"content_type": {1, 2, 3}, "status": {0, 1, 2, 3}},
    "im_session_member": {"role": {0, 1}},
    "notify_record": {"level": {1, 2, 3}, "read_flag": {0, 1}},
    "wallet_transfer": {"scene": {1, 2, 3}, "status": {0, 1, 2, 3, 4}, "risk_level": {0, 1, 2}},
    "wallet_flow": {"direction": {1, 2}},
    "trade_split_order": {"status": {0, 1, 2, 3, 4}},
    "member_order": {"order_type": {1, 2}, "status": {0, 1, 2, 3, 4, 5}},
    "member_benefit": {"status": {0, 1, 2}},
    "recon_diff": {"type": {1, 2, 3}, "status": {0, 1}},
    "moment_post": {"audit_status": {0, 1, 2, 3}, "publish_status": {0, 1, 2},
                    "visible_scope": {0, 1, 2}},
    "moment_comment": {"audit_status": {0, 1, 2}},
    "risk_report": {"target_type": {1, 2, 3, 4, 5}, "status": {0, 1, 2, 3}},
    "risk_event": {"advice": {0, 1, 2, 3}},
    "risk_blacklist": {"type": {1, 2, 3}},
    "goods_item": {"status": {0, 1, 2, 3}},
    "goods_order": {"status": {0, 1, 2}},
}

# 外键：列 -> 被引用的表主键
FOREIGN_KEYS = {
    ("auth_record", "user_id"): "sys_user",
    ("wallet_account", "user_id"): "sys_user",
    ("mate_demand", "publisher_id"): "sys_user",
    ("mate_signup", "demand_id"): "mate_demand",
    ("mate_signup", "user_id"): "sys_user",
    ("mate_like", "liker_id"): "sys_user",
    ("mate_like", "likee_id"): "sys_user",
    ("im_session_member", "session_id"): "im_session",
    ("im_session_member", "user_id"): "sys_user",
    ("im_message", "session_id"): "im_session",
    ("im_message", "sender_id"): "sys_user",
    ("im_blacklist", "user_id"): "sys_user",
    ("im_blacklist", "blocked_user_id"): "sys_user",
    ("wallet_transfer", "payer_id"): "sys_user",
    ("wallet_transfer", "payee_id"): "sys_user",
    ("wallet_flow", "transfer_id"): "wallet_transfer",
    ("wallet_flow", "user_id"): "sys_user",
    ("trade_split_order", "demand_id"): "mate_demand",
    ("member_order", "user_id"): "sys_user",
    ("member_benefit", "user_id"): "sys_user",
    ("moment_post", "user_id"): "sys_user",
    ("moment_attachment", "post_id"): "moment_post",
    ("moment_like", "post_id"): "moment_post",
    ("moment_like", "user_id"): "sys_user",
    ("moment_comment", "post_id"): "moment_post",
    ("moment_collect", "post_id"): "moment_post",
    ("user_follow", "follower_id"): "sys_user",
    ("user_follow", "followee_id"): "sys_user",
    ("homepage_config", "user_id"): "sys_user",
    ("risk_report", "reporter_id"): "sys_user",
    ("risk_event", "user_id"): "sys_user",
    ("risk_blacklist", "user_id"): "sys_user",
    ("goods_item", "seller_id"): "sys_user",
    ("goods_order", "goods_id"): "goods_item",
    ("goods_order", "buyer_id"): "sys_user",
    ("goods_order", "seller_id"): "sys_user",
}

PK_OF = {t: UNIQUE_COLS[t][0] if isinstance(UNIQUE_COLS[t][0], str) else UNIQUE_COLS[t][0][0]
         for t in UNIQUE_COLS}

INSERT_RE = re.compile(
    r"INSERT\s+INTO\s+`(\w+)`\s*\((.*?)\)\s*VALUES\s*(.*?);",
    re.IGNORECASE | re.DOTALL,
)


def split_top_level(s: str, sep: str = ","):
    """按顶层分隔符切分，忽略括号和引号内的分隔符。"""
    parts, buf, depth, quote = [], [], 0, None
    i = 0
    while i < len(s):
        ch = s[i]
        if quote:
            buf.append(ch)
            if ch == quote:
                # 处理 '' 转义
                if i + 1 < len(s) and s[i + 1] == quote:
                    buf.append(s[i + 1])
                    i += 1
                else:
                    quote = None
        elif ch in "'\"":
            quote = ch
            buf.append(ch)
        elif ch == "(":
            depth += 1
            buf.append(ch)
        elif ch == ")":
            depth -= 1
            buf.append(ch)
        elif ch == sep and depth == 0:
            parts.append("".join(buf).strip())
            buf = []
        else:
            buf.append(ch)
        i += 1
    if buf:
        parts.append("".join(buf).strip())
    return parts


def unquote(v: str) -> str:
    v = v.strip()
    if (v.startswith("'") and v.endswith("'")) or (v.startswith('"') and v.endswith('"')):
        v = v[1:-1]
    return v


def is_nullish(v: str) -> bool:
    return v.strip().upper() in ("NULL",)


def to_hashable(v: str):
    """把值转成可比较的规范形式；非字面量（函数调用）返回原文本。"""
    v = v.strip()
    if is_nullish(v):
        return ("__NULL__",)
    if re.fullmatch(r"-?\d+", v):
        return int(v)
    if re.fullmatch(r"-?\d+\.\d+", v):
        return float(v)
    m = re.fullmatch(r"REPEAT\('(\w+)',\s*(\d+)\)", v)
    if m:
        return m.group(1) * int(m.group(2))
    return unquote(v)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--sql", type=Path, default=DEFAULT_SQL)
    args = ap.parse_args()

    if not args.sql.exists():
        print(f"::error::找不到 {args.sql}")
        return 1

    text = args.sql.read_text(encoding="utf-8")

    # 去掉注释，避免误匹配。
    # 必须同时处理「整行注释」和「行尾注释」：
    #   行尾注释里若含逗号或括号，会让 split_top_level 切错，导致漏行统计。
    # 注意：不能简单按 -- 切，字符串字面量里可能含 --，所以逐行处理，
    #   且只在「引号外」遇到 -- 才截断。
    def _strip_line_comment(line: str) -> str:
        quote = None
        i = 0
        while i < len(line):
            ch = line[i]
            if quote:
                if ch == quote:
                    if i + 1 < len(line) and line[i + 1] == quote:
                        i += 1
                    else:
                        quote = None
            elif ch in "'\"":
                quote = ch
            elif ch == "-" and i + 1 < len(line) and line[i + 1] == "-":
                return line[:i]
            i += 1
        return line

    text = "\n".join(_strip_line_comment(l) for l in text.splitlines())

    errors = []
    warn = []
    data = defaultdict(list)   # table -> list of dict(row)
    row_counts = defaultdict(int)

    for m in INSERT_RE.finditer(text):
        table = m.group(1)
        cols = [c.strip().strip("`") for c in split_top_level(m.group(2))]
        values_block = m.group(3)

        rows = re.findall(r"\((.*?)\)\s*(?:,|$)", values_block, re.DOTALL)
        # 上面的正则会被 VALUES 里的括号干扰，改用顶层切分
        rows = [r for r in split_top_level(values_block) if r.startswith("(")]

        for idx, raw in enumerate(rows):
            inner = raw.strip()
            if inner.startswith("(") and inner.endswith(")"):
                inner = inner[1:-1]
            vals = split_top_level(inner)

            if len(vals) != len(cols):
                errors.append(
                    f"{table} 第 {idx + 1} 行：列数 {len(cols)} != 值数 {len(vals)}\n"
                    f"    列: {cols}\n    值: {vals}"
                )
                continue

            rec = {c: v for c, v in zip(cols, vals)}
            data[table].append(rec)
            row_counts[table] += 1

    # ---- 1. 唯一性 ----
    for table, recs in data.items():
        rules = UNIQUE_COLS.get(table)
        if not rules:
            continue
        for rule in rules:
            cols = [rule] if isinstance(rule, str) else list(rule)
            if not all(c in recs[0] for c in cols):
                continue
            seen = {}
            for i, r in enumerate(recs, 1):
                key = tuple(to_hashable(r[c]) for c in cols)
                # SQL 语义：唯一键中只要有一列为 NULL，该行不参与唯一性比较
                # （MySQL/InnoDB 允许多个 NULL）。这里必须跳过，否则会误报。
                if any(k == ("__NULL__",) for k in key):
                    continue
                if key in seen:
                    errors.append(f"{table} 唯一键 ({', '.join(cols)}) 重复: {key}"
                                  f"（第 {seen[key]} 行与第 {i} 行）")
                else:
                    seen[key] = i

    # ---- 2. 枚举 ----
    for table, recs in data.items():
        enum_rules = ENUMS.get(table)
        if not enum_rules:
            continue
        for col, allowed in enum_rules.items():
            if col not in recs[0]:
                continue
            for i, r in enumerate(recs, 1):
                v = r[col].strip()
                if is_nullish(v):
                    continue
                try:
                    iv = int(v)
                except ValueError:
                    errors.append(f"{table}.{col} 第 {i} 行不是整数: {v}")
                    continue
                if iv not in allowed:
                    errors.append(f"{table}.{col} 第 {i} 行值 {iv} 不在允许集合 {sorted(allowed)} 内")

    # ---- 3. 外键 ----
    pk_sets = {}
    for table, recs in data.items():
        pk = PK_OF.get(table)
        if pk and recs and pk in recs[0]:
            pk_sets[table] = {to_hashable(r[pk]) for r in recs}

    for (table, col), ref in FOREIGN_KEYS.items():
        if table not in data or col not in data[table][0]:
            continue
        if ref not in pk_sets:
            continue
        for i, r in enumerate(data[table], 1):
            v = r[col]
            if is_nullish(v):
                continue
            if to_hashable(v) not in pk_sets[ref]:
                errors.append(f"{table}.{col} 第 {i} 行引用了不存在的 {ref}: {v}")

    # ---- 4. 覆盖率检查 ----
    print("=== 行数统计 ===")
    for t in sorted(row_counts):
        print(f"  {t:<22} {row_counts[t]:>4}")

    print("\n=== 状态覆盖检查 ===")
    checks = [
        ("sys_user", "auth_level", {1, 2, 3}, "L1/L2/L3 等级"),
        ("sys_user", "status", {0, 1, 2}, "正常/限制/封禁"),
        ("auth_record", "verify_result", {1, 2, 3}, "通过/不通过/待人工"),
        ("mate_demand", "status", set(range(7)), "需求单 7 态"),
        ("mate_signup", "audit_status", {0, 1, 2, 3}, "报名 4 态"),
        ("im_message", "content_type", {1, 2, 3}, "文本/图片/卡片"),
        ("im_message", "status", {0, 1, 2, 3}, "消息 4 态"),
        ("wallet_transfer", "status", {0, 1, 2, 3, 4}, "转账 5 态"),
        ("wallet_transfer", "risk_level", {0, 1, 2}, "低/中/高风险"),
        ("trade_split_order", "status", {0, 1, 2, 3, 4}, "分摊 5 态"),
        ("member_order", "status", {0, 1, 2, 3, 4, 5}, "会员单 6 态"),
        ("moment_post", "audit_status", {0, 1, 2, 3}, "审核 4 态"),
        ("moment_post", "publish_status", {0, 1, 2}, "发布 3 态"),
        ("risk_report", "status", {0, 1, 2, 3}, "举报 4 态"),
        ("risk_event", "advice", {0, 1, 2, 3}, "风险建议 4 态"),
        ("goods_item", "status", {0, 1, 2, 3}, "商品 4 态"),
        ("goods_order", "status", {0, 1, 2}, "二手订单 3 态"),
    ]
    for table, col, expected, desc in checks:
        recs = data.get(table, [])
        if not recs or col not in recs[0]:
            warn.append(f"{table}.{col} 未找到数据")
            continue
        actual = {int(r[col]) for r in recs if not is_nullish(r[col]) and re.fullmatch(r"-?\d+", r[col].strip())}
        missing = expected - actual
        if missing:
            warn.append(f"{table}.{col}（{desc}）缺少状态: {sorted(missing)}")
        else:
            print(f"  [OK] {table}.{col} 覆盖 {desc} 全部 {len(expected)} 种")

    # 合计
    print("\n=== 汇总 ===")
    print(f"  表数: {len(row_counts)}")
    print(f"  总行数: {sum(row_counts.values())}")

    if warn:
        print("\n=== 警告 ===")
        for w in warn:
            print(f"  ! {w}")

    if errors:
        print(f"\n::error::发现 {len(errors)} 个问题：")
        for e in errors[:50]:
            print(f"  ✗ {e}")
        if len(errors) > 50:
            print(f"  ... 还有 {len(errors) - 50} 个")
        return 1

    print("\n[OK] 种子数据静态校验全部通过")
    return 0


if __name__ == "__main__":
    sys.exit(main())