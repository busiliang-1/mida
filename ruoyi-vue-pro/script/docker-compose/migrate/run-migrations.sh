#!/bin/sh
# 觅搭 M 系列迁移执行器（一次性容器，跑在 mysql:8.4 镜像里）
#
# 为什么需要它（B-11 的根因）：
#   docker 的 /docker-entrypoint-initdb.d 只在「首次创建数据卷」时执行，
#   存量库永远不会重放后来新增的 M9~M12 —— 于是 wallet_flow.transfer_id 一直是
#   NOT NULL，充值写流水直接 500。initdb 只能保证「新库正确」，
#   保证不了「老库跟上」，所以存量库必须有一条独立的、可重复执行的补迁移通道。
#
# 幂等前提（重要）：
#   sql/mate/M*.sql 全部是幂等 DDL：CREATE TABLE IF NOT EXISTS、
#   先查 information_schema 再 ALTER、MODIFY COLUMN 天然可重放，且不含 INSERT。
#   因此重放安全。scripts/ci/check_sql_migrate.py 守住这条底线，
#   非幂等的迁移脚本进不了仓库。
#
# 执行记录：
#   mate_schema_migration 里登记过的文件直接 SKIP；
#   已登记但内容变了（checksum 不一致）只告警、不中断——正确处理是新增一个迁移文件，
#   而不是回头改一个已经在别人库里执行过的文件。
set -eu

MYSQL_HOST="${MYSQL_HOST:-mysql}"
MYSQL_PORT="${MYSQL_PORT:-3306}"
MYSQL_DATABASE="${MYSQL_DATABASE:-ruoyi-vue-pro}"
MIG_DIR="${MIG_DIR:-/migrations}"

# 用 MYSQL_PWD 传密码：空密码也只是空字符串，不会像 -p 那样转成交互式提示
MYSQL_PWD="${MYSQL_ROOT_PASSWORD:-}"
export MYSQL_PWD

# 空密码时不要带 -p（-p 后面为空会强制交互输入密码，容器里会直接卡死）
mysql_cli() {
    mysql --protocol=TCP -h "$MYSQL_HOST" -P "$MYSQL_PORT" -u root \
        --default-character-set=utf8mb4 --connect-timeout=5 "$@"
}

log() { echo "[migrate] $*"; }
die() { echo "[migrate][FATAL] $*" >&2; exit 1; }

# ---------------------------------------------------------------- 1. 等库可连
# depends_on healthy 已经保证 mysqld 初始化完成，这里只做兜底：
# 底座 SQL 很大，健康检查通过后业务库仍可能差最后几条语句。
tries=0
until mysql_cli -e "SELECT 1" >/dev/null 2>&1; do
    tries=$((tries + 1))
    [ "$tries" -ge 60 ] && die "探测 60 次（约 60 秒）仍连不上 ${MYSQL_HOST}:${MYSQL_PORT}"
    sleep 1
done
log "已连上 MySQL ${MYSQL_HOST}:${MYSQL_PORT}"

# ------------------------------------------------------- 2. 建库 + 建执行记录表
mysql_cli -e "CREATE DATABASE IF NOT EXISTS \`${MYSQL_DATABASE}\`
              DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci" \
    || die "创建数据库 ${MYSQL_DATABASE} 失败"

mysql_cli -D "$MYSQL_DATABASE" -e "CREATE TABLE IF NOT EXISTS \`mate_schema_migration\` (
    \`filename\`   varchar(128) NOT NULL COMMENT '迁移文件名，如 M9__wallet_flow_nullable.sql',
    \`checksum\`   char(64)     NOT NULL DEFAULT '-' COMMENT '文件内容 sha256，用于发现已执行迁移被改动',
    \`applied_at\` datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '执行时间',
    PRIMARY KEY (\`filename\`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='M 系列迁移执行记录（幂等账本）'" \
    || die "创建 mate_schema_migration 失败"

# ------------------------------------------------------------- 3. 按版本序取文件
# 不能用 ls 的字典序：M10 会排在 M2 前面。sort -V 才是 M2 < M10 的自然序。
# sort 不带 -V 的极端环境退回字典序（仅顺序受影响，幂等脚本仍可执行完）。
list_migrations() {
    set -- "$MIG_DIR"/M*.sql
    [ -e "$1" ] || return 0
    for f in "$@"; do printf '%s\n' "$f"; done | {
        if sort -V </dev/null >/dev/null 2>&1; then sort -V; else sort; fi
    }
}

files=$(list_migrations)
[ -n "$files" ] || die "在 ${MIG_DIR} 下没找到任何 M*.sql，检查目录挂载"

# --------------------------------------------------------------- 4. 逐个执行
ran=0
skipped=0
drift=""

for file in $files; do
    name=$(basename "$file")
    checksum=$(sha256sum "$file" 2>/dev/null | cut -d' ' -f1)
    [ -n "$checksum" ] || checksum="-"     # 没有 sha256sum 时只记账不校验

    recorded=$(mysql_cli -D "$MYSQL_DATABASE" -N -B \
        -e "SELECT checksum FROM \`mate_schema_migration\` WHERE filename='${name}'") \
        || die "读取执行记录失败（${name}）"

    if [ -n "$recorded" ]; then
        if [ "$recorded" != "-" ] && [ "$checksum" != "-" ] && [ "$recorded" != "$checksum" ]; then
            drift="${drift}${name}
"
        fi
        log "SKIP ${name}（已于此前执行）"
        skipped=$((skipped + 1))
        continue
    fi

    log "RUN  ${name}"
    # mysql 批处理模式默认遇错即停并返回非 0，所以不需要 --force
    if ! mysql_cli -D "$MYSQL_DATABASE" < "$file"; then
        die "${name} 执行失败。修好该脚本后重跑：docker compose -f docker-compose-dev.yml run --rm migrate"
    fi

    mysql_cli -D "$MYSQL_DATABASE" \
        -e "INSERT INTO \`mate_schema_migration\`(filename, checksum) VALUES ('${name}','${checksum}')" \
        || die "登记执行记录失败（${name}）"
    ran=$((ran + 1))
done

# --------------------------------------------------------------- 5. 自检 + 汇报
log "执行 ${ran} 个，跳过 ${skipped} 个"

# B-11 的直接症状列：充值能写流水的前提就是它为 YES
nullable=$(mysql_cli -D "$MYSQL_DATABASE" -N -B -e "SELECT IS_NULLABLE
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA='${MYSQL_DATABASE}' AND TABLE_NAME='wallet_flow' AND COLUMN_NAME='transfer_id'")
if [ -n "$nullable" ]; then
    if [ "$nullable" = "YES" ]; then
        log "自检 wallet_flow.transfer_id IS_NULLABLE=YES（充值流水可写，B-11 症状已消除）"
    else
        log "[WARN] wallet_flow.transfer_id IS_NULLABLE=${nullable}，M9 未生效，充值仍会 500" >&2
    fi
else
    log "[WARN] 找不到 wallet_flow.transfer_id，底座/业务表可能还没建全" >&2
fi

if [ -n "$drift" ]; then
    echo "[migrate][WARN] 以下迁移文件已执行过但内容被改动，存量库与仓库不一致：" >&2
    printf '%s' "$drift" | while IFS= read -r n; do
        [ -n "$n" ] && echo "  - $n" >&2
    done
    echo "[migrate][WARN] 正确做法是新增一个迁移文件，不要改已执行过的文件" >&2
fi

log "迁移完成"
