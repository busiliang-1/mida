# -*- coding: utf-8 -*-
"""初始化脚本漏挂检查：sql/mate/*.sql 是否全部被 docker-compose-dev.yml 挂进初始化目录。

为什么需要这个检查：
    docker 的 /docker-entrypoint-initdb.d 只执行"被挂载进去的"文件。
    M8~M12、M1__auth_email_login 一度都没挂，新库永远缺 goods_item.original_price、
    sys_user.password 这些列，接口报 Unknown column 然后 500 —— 靠人工 review 看不出，
    因为 SQL 文件本身是对的，错在编排文件没引用它。

检查三件事：
    1. sql/mate 下每个脚本都在 compose 里挂载了（反之不允许挂不存在的文件）
    2. target 序号是 01 连续递增的两位数（docker 按文件名字典序执行）
    3. 序号顺序 == 迁移的语义顺序（M1 < M1__email < M2 < ... < M12）

用法：
    python scripts/ci/check_sql_bootstrap.py
退出码 0 表示一致，1 表示有问题（可直接当 CI 门禁）。
"""
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent.parent
COMPOSE = ROOT / "ruoyi-vue-pro" / "script" / "docker-compose" / "docker-compose-dev.yml"
SQL_DIR = ROOT / "ruoyi-vue-pro" / "sql" / "mate"

# 底座两份也必须挂，且固定在前两位
BASE_FILES = [
    ("../../sql/mysql/ruoyi-vue-pro.sql", "01-ruoyi-vue-pro.sql"),
    ("../../sql/mysql/quartz.sql", "02-quartz.sql"),
]


def migration_key(name: str):
    """M1__auth.sql < M1__auth_email_login.sql < M2__match.sql < M10__... （按数字自然序）"""
    m = re.match(r"^M(\d+)__(.+)\.sql$", name)
    if not m:
        return (10 ** 6, name)
    return (int(m.group(1)), m.group(2))


def parse_mounts(text: str):
    """从 compose 里抽出 [(source, target)]，只认 bind 挂载到 initdb 的那几条。"""
    mounts = []
    pattern = re.compile(
        r"source:\s*(\S+\.sql)\s*\n\s*target:\s*(\S*docker-entrypoint-initdb\.d/([^\s:]+))",
        re.M,
    )
    for m in pattern.finditer(text):
        mounts.append((m.group(1).strip(), m.group(3).strip()))
    return mounts


def is_mate_sql(source: str) -> bool:
    """来源路径是否指向 sql/mate/ 下的业务迁移脚本。"""
    return "/sql/mate/" in source.replace("\\", "/") or source.startswith("../sql/mate/")


def main():
    problems = []

    if not COMPOSE.exists():
        print(f"[错误] 找不到编排文件：{COMPOSE}")
        return 1
    if not SQL_DIR.is_dir():
        print(f"[错误] 找不到迁移目录：{SQL_DIR}")
        return 1

    mounts = parse_mounts(COMPOSE.read_text(encoding="utf-8"))
    if not mounts:
        print("[错误] 编排文件里没有解析到任何 SQL 挂载，写法可能变了，请更新本脚本")
        return 1

    mounted_all = {Path(src).name for src, _ in mounts}
    # sql/mate 之外（底座、quartz）的挂载不参与目录比对，否则会误报"文件不存在"
    mounted = {Path(src).name for src, _ in mounts if is_mate_sql(src)}
    on_disk = {p.name for p in SQL_DIR.glob("*.sql")}

    missing = sorted(on_disk - mounted, key=migration_key)
    dangling = sorted(mounted - on_disk)
    for name in missing:
        problems.append(f"漏挂：sql/mate/{name} 没有出现在 docker-compose-dev.yml")
    for name in dangling:
        problems.append(f"挂载了不存在的文件：sql/mate/{name}")

    # 序号：01 起连续、两位
    targets = [t for _, t in mounts]
    expect = [f"{i:02d}" for i in range(1, len(targets) + 1)]
    actual = [t.split("-", 1)[0] for t in targets]
    if actual != expect:
        problems.append(f"序号不连续：{actual}，应为 {expect}")

    # 底座固定前两位
    for i, (src, tgt) in enumerate(BASE_FILES):
        if i >= len(mounts) or mounts[i] != (src, f"{expect[i]}-{tgt.split('-', 1)[1]}"):
            problems.append(f"第 {i + 1} 个挂载应为 {src} -> {expect[i]}-{tgt}")

    # 语义顺序：挂载顺序 == 迁移文件名自然排序
    mounted_mate = [name for src, _ in mounts if (name := Path(src).name) in on_disk]
    if mounted_mate != sorted(mounted_mate, key=migration_key):
        problems.append("挂载顺序与迁移版本顺序不一致：\n"
                        f"    实际 {mounted_mate}\n"
                        f"    应为 {sorted(mounted_mate, key=migration_key)}")

    print("初始化挂载清单：")
    for src, tgt in mounts:
        print(f"  {tgt:<40} <- {src}")

    print(f"\n磁盘迁移脚本 {len(on_disk)} 个，已挂载 {len(mounted)} 个")
    if problems:
        print("\n发现问题：")
        for p in problems:
            print(f"  [X] {p}")
        return 1
    print("结论：sql/mate 下脚本已全部按版本顺序挂入初始化目录")
    return 0


if __name__ == "__main__":
    sys.exit(main())
