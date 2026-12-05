#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
VO 文档一致性检查：找出「类名重复导致 OpenAPI schema 互相覆盖」的 VO。

## 为什么需要

Spring 生成 OpenAPI 时按简单类名做 schema key。多个 controller 里都有内嵌
record `ReviewReqVO` 时，后生成的会覆盖先生成的，文档里只剩一份 ——
而前端按文档写参数就会 400。

本脚本两种检查：
  1. 统计 controller 下所有 record 的类名重复情况（不需要后端）
  2. 对比 Java record 字段与 OpenAPI schema 字段（需要后端在跑）

## 用法

    # 只检查类名重复（不需要后端）
    python scripts/ci/check_vo_schema.py --dup-only

    # 完整检查（需要后端 48080 在跑）
    python scripts/ci/check_vo_schema.py

## 退出码

    0 = 无问题
    1 = 发现重名或字段不一致
"""
import argparse
import json
import re
import sys
import urllib.request
from collections import defaultdict
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
CTRL = ROOT / "ruoyi-vue-pro/yudao-module-mate/src/main/java/cn/iocoder/yudao/module/mate/controller"
API = "http://127.0.0.1:48080/v3/api-docs"

# 这些重名是历史遗留、暂不阻塞的（后续应改成唯一名）
KNOWN_DUP_ALLOW = set()

REC_RE = re.compile(r"public\s+record\s+(\w+)\s*\((.*?)\)\s*\{", re.S)


def split_params(s: str):
    """按顶层逗号切分，忽略 () {} <> 内部逗号。"""
    out, depth, cur = [], 0, []
    for ch in s:
        if ch in "({<[":
            depth += 1
        elif ch in ")}>]":
            depth -= 1
        if ch == "," and depth == 0:
            out.append("".join(cur))
            cur = []
        else:
            cur.append(ch)
    if cur:
        out.append("".join(cur))
    return [x.strip() for x in out if x.strip()]


def parse_records():
    """返回 {record名: [(文件, [字段名])]}"""
    recs = defaultdict(list)
    for f in CTRL.rglob("*.java"):
        text = f.read_text(encoding="utf-8")
        for m in REC_RE.finditer(text):
            name, params = m.group(1), m.group(2)
            fields = []
            for p in split_params(params):
                p = re.sub(r"@[\w.]+(?:\([^()]*(?:\([^()]*\)[^()]*)*\))?\s*", "", p).strip()
                if not p:
                    continue
                p = re.sub(r"<[^>]*>", "", p).strip()
                parts = p.split()
                if parts:
                    fields.append(parts[-1])
            recs[name].append((str(f.relative_to(ROOT)), fields))
    return recs


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--dup-only", action="store_true", help="只查类名重复，不请求后端")
    args = ap.parse_args()

    if not CTRL.exists():
        print(f"::error::找不到 controller 目录: {CTRL}")
        return 1

    recs = parse_records()
    dups = {n: v for n, v in recs.items() if len(v) > 1 and n not in KNOWN_DUP_ALLOW}

    print(f"扫描 {len(recs)} 个 record，其中 {len(dups)} 个类名重复\n")

    if dups:
        print("::error::以下 VO 类名重复，OpenAPI schema 会互相覆盖：\n")
        for name, items in sorted(dups.items(), key=lambda x: -len(x[1])):
            print(f"  {name}  ({len(items)} 处)")
            for path, fields in items:
                short = path.replace("ruoyi-vue-pro/yudao-module-mate/src/main/java/cn/iocoder/yudao/module/mate/", "")
                print(f"      {short}")
                print(f"          字段: {fields}")
            # 字段不同才是真问题
            field_sets = {tuple(sorted(f)) for _, f in items}
            if len(field_sets) > 1:
                print(f"      ⚠ 字段不同 → 文档会显示其中一个，其余接口按文档写会失败")
            print()
    else:
        print("[OK] 没有重复的 VO 类名")

    if args.dup_only:
        return 1 if dups else 0

    # ---- 字段级对比 ----
    print("=" * 70)
    print("字段级对比（Java record vs OpenAPI schema）")
    print("=" * 70)
    try:
        with urllib.request.urlopen(API, timeout=15) as r:
            docs = json.loads(r.read().decode())
    except Exception as e:
        print(f"::warning::无法获取 OpenAPI（{e}），跳过字段对比")
        return 1 if dups else 0

    schemas = docs.get("components", {}).get("schemas", {})
    mismatches = []
    for name, items in recs.items():
        if name not in schemas or len(items) > 1:
            continue  # 重名的已在上面报过
        api_fields = set(schemas[name].get("properties", {}).keys())
        java_fields = set(items[0][1])
        if not api_fields or not java_fields:
            continue
        if api_fields != java_fields:
            mismatches.append((name, items[0][0], api_fields - java_fields, java_fields - api_fields))

    if mismatches:
        print(f"\n::error::发现 {len(mismatches)} 个字段不一致：\n")
        for name, path, only_api, only_java in mismatches:
            print(f"  {name}  ({path})")
            if only_api:
                print(f"      文档有、代码没有: {sorted(only_api)}")
            if only_java:
                print(f"      代码有、文档没有: {sorted(only_java)}")
    else:
        print("\n[OK] 非重名 VO 的字段全部一致")

    return 1 if (dups or mismatches) else 0


if __name__ == "__main__":
    sys.exit(main())