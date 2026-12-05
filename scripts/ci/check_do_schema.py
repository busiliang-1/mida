#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
DO 字段 vs 数据库列 一致性检查。

## 为什么需要

Java 的 DO 类（@TableName）引用了某列，但 SQL DDL 里没定义，
运行时报 `Unknown column 'xxx' in 'field list'` —— 接口 500。

这类问题静态校验抓不到（check_seed.py 只看 SQL 内部一致性），
只有真跑起来才暴露。本脚本把它变成启动前就能发现的问题。

## 用法

    # 检查 DDL 与 DO（不需要数据库，CI 可跑）
    python scripts/ci/check_do_schema.py --from-ddl

    # 检查真实数据库与 DO（需要数据库在跑）
    python scripts/ci/check_do_schema.py --from-db

## 退出码

    0 = 一致
    1 = 发现缺失字段
"""
import argparse
import re
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
DO_DIR = ROOT / "ruoyi-vue-pro/yudao-module-mate/src/main/java/cn/iocoder/yudao/module/mate/dal/dataobject"
SQL_DIR = ROOT / "ruoyi-vue-pro/sql/mate"

CONTAINER = "mida-dev-mysql-1"
DB_NAME = "ruoyi-vue-pro"

# 从 DO 中排除的字段（非数据库列）
IGNORE_FIELDS = {"serialVersionUID"}


def camel_to_snake(name: str) -> str:
    """originalPrice -> original_price"""
    return re.sub(r"([A-Z])", r"_\1", name).lower().lstrip("_")


def load_from_ddl() -> dict:
    """从 SQL 文件解析 {表: {列}}

    必须同时识别两种写法：
      1. CREATE TABLE ... ( `col` ... )      —— 基线建表
      2. ALTER TABLE ... ADD COLUMN `col`    —— 增量补列（M8+ 常用）

    只认 CREATE 会漏掉所有增量列，导致大量误报。
    """
    create_re = re.compile(
        r"CREATE TABLE (?:IF NOT EXISTS )?`(\w+)`\s*\((.*?)\)\s*ENGINE", re.S)
    alter_re = re.compile(
        r"ALTER TABLE `(\w+)`(.*?);", re.S | re.I)
    add_col_re = re.compile(r"ADD\s+COLUMN\s+`(\w+)`", re.I)
    col_re = re.compile(r"^\s*`(\w+)`\s+[A-Za-z]", re.M)

    tables = {}
    for f in sorted(SQL_DIR.glob("M*__*.sql")):
        text = f.read_text(encoding="utf-8")

        # 1. CREATE TABLE
        for m in create_re.finditer(text):
            tname, body = m.group(1), m.group(2)
            cols = set(col_re.findall(body))
            cols -= {"PRIMARY", "UNIQUE", "KEY", "INDEX", "CONSTRAINT"}
            if cols:
                tables.setdefault(tname, set()).update(cols)

        # 2. ALTER TABLE ... ADD COLUMN
        for m in alter_re.finditer(text):
            tname, body = m.group(1), m.group(2)
            added = set(add_col_re.findall(body))
            if added:
                tables.setdefault(tname, set()).update(added)

    return tables


def load_from_db() -> dict:
    """从真实数据库解析 {表: {列}}"""
    sql = ("SELECT TABLE_NAME, COLUMN_NAME FROM information_schema.COLUMNS "
           f"WHERE TABLE_SCHEMA='{DB_NAME}';")
    r = subprocess.run(
        ["docker", "exec", "-i", CONTAINER, "mysql", "-u", "root", "-N", "-e", sql],
        capture_output=True, text=True, encoding="utf-8", errors="replace",
    )
    if r.returncode != 0:
        print(f"::error::查询数据库失败: {r.stderr.strip()[:200]}")
        sys.exit(1)

    tables = {}
    for line in r.stdout.splitlines():
        line = line.strip()
        if "\t" not in line:
            continue
        t, c = line.split("\t", 1)
        tables.setdefault(t.strip(), set()).add(c.strip())
    return tables


def parse_do_fields(java_text: str):
    """解析 DO 的字段，跳过 @TableField(exist = false) 的临时字段。

    返回 [(字段名, 是否临时)]
    """
    fields = []
    # 逐个 private 字段，往前回溯它的注解块
    pattern = re.compile(
        r"((?:\s*@[\w.]+(?:\([^)]*\))?)*)"      # 注解块（可多个）
        r"\s*private\s+(?!static)[\w<>,.\[\]\s]+?\s+(\w+)\s*;"
    )
    for m in pattern.finditer(java_text):
        annos, fname = m.group(1), m.group(2)
        if fname in IGNORE_FIELDS:
            continue
        # @TableField(exist = false) 表示非数据库列
        transient = bool(re.search(r"exist\s*=\s*false", annos))
        fields.append((fname, transient))
    return fields


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--from-ddl", action="store_true",
                    help="对照 SQL DDL 文件检查（默认）")
    ap.add_argument("--from-db", action="store_true",
                    help="对照真实数据库检查")
    args = ap.parse_args()

    if not DO_DIR.exists():
        print(f"::error::找不到 DO 目录: {DO_DIR}")
        return 1

    source_desc = "真实数据库" if args.from_db else "SQL DDL 文件"
    schema = load_from_db() if args.from_db else load_from_ddl()
    print(f"数据源: {source_desc}（{len(schema)} 张表）\n")

    problems = []
    checked = 0

    for f in sorted(DO_DIR.rglob("*.java")):
        text = f.read_text(encoding="utf-8")
        m = re.search(r'@TableName\((?:value\s*=\s*)?"(\w+)"', text)
        if not m:
            continue
        table = m.group(1)

        if table not in schema:
            problems.append(f"[缺表] {table}   (DO: {f.name})")
            continue

        checked += 1
        for fname, transient in parse_do_fields(text):
            if transient:
                continue
            col = camel_to_snake(fname)
            if col not in schema[table]:
                problems.append(
                    f"[缺列] {table}.{col}   (DO: {f.name} 字段 {fname})")

    print(f"检查了 {checked} 个 DO 对应的表")

    if problems:
        print(f"\n::error::发现 {len(problems)} 处不一致：\n")
        for p in problems:
            print("  " + p)
        print("\n修复：在对应 M*__*.sql 中补上列定义（不要只改本地库）")
        return 1

    print("\n[OK] DO 字段与表结构完全一致")
    return 0


if __name__ == "__main__":
    sys.exit(main())