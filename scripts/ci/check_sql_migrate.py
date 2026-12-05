# -*- coding: utf-8 -*-
"""迁移可重放检查：sql/mate/M*.sql 是否幂等 + migrate 执行器是否接线正确。

为什么需要这个检查（B-11 的教训）：
    initdb 只在数据卷为空时执行一次，存量库要跟上新增迁移，只能靠 migrate 服务
    把 M*.sql 重放一遍。重放安全的前提是「每个迁移都可重复执行」。
    只要有人写了一条裸 ALTER TABLE ADD COLUMN，重放就会 Duplicate column 中断，
    migrate 服务一挂，后面的迁移全不执行 —— 而且是在别人机器上才发现。
    所以把「幂等」变成 CI 门禁，而不是靠 review 记忆。

检查两件事：
    1. 幂等性：不允许裸 CREATE TABLE / 裸 ADD COLUMN / DROP / 无 IGNORE 的 INSERT /
       UPDATE / DELETE；ALTER 必须要么被 information_schema 守卫、要么是 MODIFY COLUMN
    2. 接线：docker-compose-dev.yml 里有 migrate 服务，挂 sql/mate 目录、
       依赖 mysql healthy、restart: "no"、entrypoint 指向 run-migrations.sh

用法：
    python scripts/ci/check_sql_migrate.py
退出码 0 表示通过，1 表示有问题（可直接当 CI 门禁）。
"""
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent.parent
COMPOSE = ROOT / "ruoyi-vue-pro" / "script" / "docker-compose" / "docker-compose-dev.yml"
RUNNER = ROOT / "ruoyi-vue-pro" / "script" / "docker-compose" / "migrate" / "run-migrations.sh"
SQL_DIR = ROOT / "ruoyi-vue-pro" / "sql" / "mate"


def migration_key(name: str):
    """M1__auth.sql < M1__auth_email_login.sql < M2__match.sql < M10__... （数字自然序）"""
    m = re.match(r"^M(\d+)__(.+)\.sql$", name)
    if not m:
        return (10 ** 6, name)
    return (int(m.group(1)), m.group(2))


def strip_comments(sql: str) -> str:
    """去掉 -- 行注释，避免注释里的示例 SQL 被误判。"""
    return "\n".join(line.split("--", 1)[0] for line in sql.splitlines())


def check_idempotent(name: str, sql: str):
    """返回该文件的问题列表；空列表表示可安全重放。"""
    body = strip_comments(sql)
    upper = body.upper()
    problems = []

    # --- CREATE TABLE 必须带 IF NOT EXISTS
    for m in re.finditer(r"CREATE\s+TABLE\s+(IF\s+NOT\s+EXISTS\s+)?", upper):
        if not m.group(1):
            line = upper[: m.start()].count("\n") + 1
            problems.append(f"{name}:{line} CREATE TABLE 缺少 IF NOT EXISTS，重放会 Table already exists")

    # --- 任何 DROP / TRUNCATE 都不允许：重放会丢数据
    for kw in ("DROP TABLE", "DROP COLUMN", "DROP INDEX", "TRUNCATE"):
        if kw in upper:
            problems.append(f"{name} 含 {kw}，迁移重放会破坏已有数据；删除类变更请单独评审")

    # --- 裸 ALTER：被 information_schema 守卫时走动态 SQL，视为安全
    guarded = "INFORMATION_SCHEMA" in upper and "PREPARE" in upper
    if not guarded:
        for m in re.finditer(r"^\s*ALTER\s+TABLE\s+`?(\w+)`?\s*(.*)$", body, re.M | re.I):
            tail = m.group(2).upper()
            if "MODIFY" in tail:
                continue  # MODIFY COLUMN 重复执行是幂等的
            problems.append(
                f"{name} 有裸 ALTER TABLE {m.group(1)}（{m.group(2)[:40].strip()}...），"
                f"重放会 Duplicate column/key；请改成先查 information_schema 再动态执行"
            )

    # --- 数据写入：只允许 INSERT IGNORE（真正可重复）；其余一律不许出现在迁移里
    for m in re.finditer(r"^\s*(INSERT|UPDATE|DELETE)\b", body, re.M | re.I):
        kw = m.group(1).upper()
        line = body[: m.start()].count("\n") + 1
        if kw == "INSERT":
            snippet = body[m.start(): m.start() + 40].upper()
            if "INSERT IGNORE" not in snippet:
                problems.append(f"{name}:{line} INSERT 未使用 IGNORE，重放会写重复数据")
        else:
            problems.append(f"{name}:{line} 迁移里出现 {kw}，重放会重复修改数据；请改为幂等写法或单独数据脚本")

    return problems


def check_wiring(text: str, problems):
    """migrate 服务的接线检查：少一项就可能该跑的时候没跑。"""
    if "\n  migrate:" not in "\n" + text:
        problems.append("docker-compose-dev.yml 里没有 migrate 服务，存量库无法补迁移")
        return
    if "../../sql/mate:/migrations" not in text:
        problems.append("migrate 服务没有把 ../../sql/mate 挂到 /migrations")
    if "condition: service_healthy" not in text:
        problems.append("migrate 服务没有 depends_on mysql healthy，会抢在 MySQL 初始化前跑")
    if 'restart: "no"' not in text:
        problems.append('migrate 服务应设 restart: "no"，否则失败会无限重启')
    if "run-migrations.sh" not in text:
        problems.append("migrate 服务没有引用 migrate/run-migrations.sh")
    if not RUNNER.exists():
        problems.append("缺少迁移执行器脚本 migrate/run-migrations.sh")


def main():
    problems = []

    if not SQL_DIR.is_dir():
        print(f"[错误] 找不到迁移目录：{SQL_DIR}")
        return 1

    files = sorted(SQL_DIR.glob("*.sql"), key=lambda p: migration_key(p.name))
    for path in files:
        problems.extend(check_idempotent(path.name, path.read_text(encoding="utf-8")))

    if COMPOSE.exists():
        check_wiring(COMPOSE.read_text(encoding="utf-8"), problems)
    else:
        problems.append(f"找不到编排文件：{COMPOSE}")

    print("迁移脚本幂等性：")
    for path in files:
        bad = check_idempotent(path.name, path.read_text(encoding="utf-8"))
        print(f"  {'[X]' if bad else '[OK]'} {path.name}")

    if problems:
        print("\n发现问题：")
        for p in problems:
            print(f"  [X] {p}")
        return 1
    print(f"\n结论：{len(files)} 个迁移脚本全部可重放，migrate 执行器接线正确")
    return 0


if __name__ == "__main__":
    sys.exit(main())
