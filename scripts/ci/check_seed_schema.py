#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
种子数据 vs DDL 一致性检查：找出「NOT NULL 且无默认值，但 INSERT 未提供」的列。

这类问题静态校验器（check_seed.py）抓不到，因为它只校验 SQL 内部一致性，
不知道 DDL 里哪些列是必填。只有真连数据库执行才会暴露 ERROR 1364。

本脚本补上这一环：解析 DDL + 解析 INSERT，比对必填列覆盖。

用法：
    python scripts/ci/check_seed_schema.py
"""
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
SQL_DIR = ROOT / "ruoyi-vue-pro/sql/mate"
SEED = SQL_DIR / "V2__seed.sql"

CREATE_RE = re.compile(
    r"CREATE TABLE (?:IF NOT EXISTS )?`(\w+)`\s*\((.*?)\)\s*ENGINE", re.S)
COL_RE = re.compile(r"`(\w+)`\s+([A-Za-z]+[^,]*)", re.S)


def strip_line_comment(line: str) -> str:
    """去掉行尾注释，引号内的 -- 不误伤。"""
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


def parse_ddl():
    """表名 -> {列名: (not_null, has_default)}"""
    tables = {}
    for f in sorted(SQL_DIR.glob("M*__*.sql")):
        text = f.read_text(encoding="utf-8")
        for m in CREATE_RE.finditer(text):
            tname, body = m.group(1), m.group(2)
            cols = {}
            for line in body.splitlines():
                line = line.strip().rstrip(",")
                cm = COL_RE.match(line)
                if not cm:
                    continue
                col, rest = cm.group(1), cm.group(2)
                if col.upper() in ("PRIMARY", "UNIQUE", "KEY", "INDEX", "CONSTRAINT"):
                    continue
                not_null = "NOT NULL" in rest.upper()
                has_default = ("DEFAULT" in rest.upper()
                               or "AUTO_INCREMENT" in rest.upper())
                cols[col] = (not_null, has_default)
            if cols:
                tables[tname] = cols
    return tables


def parse_inserts():
    """表名 -> 插入的列集合（多次 INSERT 取并集）"""
    text = SEED.read_text(encoding="utf-8")
    text = "\n".join(strip_line_comment(l) for l in text.splitlines())
    result = {}
    for m in re.finditer(r"INSERT INTO `(\w+)`\s*\((.*?)\)\s*VALUES", text, re.S):
        tname = m.group(1)
        cols = {c.strip().strip("`") for c in m.group(2).split(",")}
        result.setdefault(tname, set()).update(cols)
    return result


def main():
    if not SEED.exists():
        print(f"::error::找不到 {SEED}")
        return 1

    tables = parse_ddl()
    inserts = parse_inserts()

    problems = []
    checked = 0
    for tname, inserted_cols in sorted(inserts.items()):
        if tname not in tables:
            print(f"::warning::INSERT 了不存在的表 {tname}（DDL 里没有）")
            continue
        checked += 1
        for col, (nn, dflt) in tables[tname].items():
            if nn and not dflt and col not in inserted_cols:
                problems.append(f"{tname}.{col}")

    print(f"检查了 {checked} 张表的 INSERT 与 DDL 一致性")

    if problems:
        print(f"\n::error::发现 {len(problems)} 个必填列未提供（执行会报 ERROR 1364）：")
        for p in problems:
            print(f"  ✗ {p}")
        return 1

    print("\n[OK] 所有 NOT NULL 且无默认值的列都已提供")
    return 0


if __name__ == "__main__":
    sys.exit(main())