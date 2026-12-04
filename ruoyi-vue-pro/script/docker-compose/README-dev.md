# 本地开发环境（MySQL + Redis）

> 只起数据库和缓存，后端用 IDE 或 `mvn spring-boot:run` 直接跑。
> 全栈部署（含 jar 打包、Nginx）请用同目录的 `docker-compose.yml`。

## 快速开始

```bash
cd ruoyi-vue-pro/script/docker-compose

# 启动
docker compose -f docker-compose-dev.yml up -d

# 查看状态（两个都要 healthy）
docker compose -f docker-compose-dev.yml ps

# 停止（保留数据）
docker compose -f docker-compose-dev.yml down

# 停止并清空数据（下次启动重新初始化表结构）
docker compose -f docker-compose-dev.yml down -v
```

## 连接信息

| 项 | 值 |
| --- | --- |
| MySQL | `127.0.0.1:3307`，用户 `root`，**空密码** |
| 库名 | `ruoyi-vue-pro` |
| Redis | `127.0.0.1:6379`，无密码 |
| 表数 | 94 张（底座 59 + 业务 35） |

> ⚠️ MySQL 用 **3307** 不是 3306，避免与本机已有实例冲突。
> 要改回 3306：`MYSQL_PORT=3306 docker compose -f docker-compose-dev.yml up -d`

## 初始化了什么

首次启动（数据卷为空）时按文件名顺序自动执行：

```
01-ruoyi-vue-pro.sql                底座表（48 张）
02-quartz.sql                       定时任务表（11 张）
03-M1__auth.sql                     sys_user / auth_record
04-M1__auth_email_login.sql         sys_user 邮箱登录增量列
05-M2__match.sql                    mate_demand / mate_signup / mate_like / mate_match
06-M3__im.sql                       im_session / im_message / im_session_member / im_blacklist / notify_record
07-M4__trade.sql                    wallet_* / trade_split_order / member_* / recon_diff
08-M5__moment.sql                   moment_* / user_follow / homepage_config
09-M6__risk.sql                     risk_report / risk_event / risk_blacklist
10-M7__goods.sql                    goods_item / goods_order / goods_category
11-M8__closure.sql                  密码/支付密码/二手支付/充值单/支付流水（含 goods_item 4 列）
12-M9__wallet_flow_nullable.sql     wallet_flow.transfer_id 放开可空
13-M10__group_manage.sql            im_session.name
14-M11__credit_log.sql              mate_credit_log
15-M12__auth_identity_mask.sql      auth_record 脱敏姓名/证件号
```

**验证表是否建全：**

```bash
docker exec mida-dev-mysql-1 mysql -u root -N -e \
  "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema='ruoyi-vue-pro';"
# 期望 94
```

顺带验证"容易漏主的列"是否到位（缺一个就会 500）：

```bash
docker exec mida-dev-mysql-1 mysql -u root -N -e "
SELECT 'goods_item', COUNT(*) FROM information_schema.columns
  WHERE table_schema='ruoyi-vue-pro' AND table_name='goods_item'
    AND column_name IN ('original_price','item_condition','city_code','view_count')
UNION ALL
SELECT 'sys_user_密码列', COUNT(*) FROM information_schema.columns
  WHERE table_schema='ruoyi-vue-pro' AND table_name='sys_user'
    AND column_name IN ('password','pay_password','email_hash');"
# 期望 4 和 3
```

## 存量数据卷：补迁移（不删数据）

初始化脚本只在**数据卷为空**时执行。如果库是早前建的（比如只跑到 M7），
新加的迁移不会自动补上，表现就是接口 500 + `Unknown column 'xxx'`。

M1__auth_email_login / M8 / M10 / M12 都已改成可重复执行（先查 `information_schema` 再决定是否 ALTER），
所以直接把全部增量脚本按顺序重放一遍即可，重复跑不会报 Duplicate column：

```bash
cd ruoyi-vue-pro/script/docker-compose

for f in ../sql/mate/M1__auth_email_login.sql \
         ../sql/mate/M8__closure.sql \
         ../sql/mate/M9__wallet_flow_nullable.sql \
         ../sql/mate/M10__group_manage.sql \
         ../sql/mate/M11__credit_log.sql \
         ../sql/mate/M12__auth_identity_mask.sql; do
  echo "== $f"
  docker exec -i mida-dev-mysql-1 mysql -uroot ruoyi-vue-pro < "$f" || exit 1
done
```

补完按上面的 `期望 94` 和列检查复核一次。

> 注意：`M1__auth.sql`~`M7__goods.sql` 是纯 `CREATE TABLE IF NOT EXISTS`，重放也安全，
> 但表结构变更没人回填存量数据，所以只在新库首次初始化时依赖它们。

## 后端怎么连

`yudao-server/src/main/resources/application-local.yaml`（已 gitignore，需自己建）：

```yaml
spring:
  datasource:
    dynamic:
      datasource:
        master:
          url: jdbc:mysql://127.0.0.1:3307/ruoyi-vue-pro?useSSL=false&serverTimezone=Asia/Shanghai&allowPublicKeyRetrieval=true&nullCatalogMeansCurrent=true&rewriteBatchedStatements=true
          username: root
          password: ''
  data:
    redis:
      host: 127.0.0.1
      port: 6379

yudao:
  mate:
    internal-token: dev-internal-token   # 内部接口密钥，为空则一律拒绝
    pay:
      mock-secret: dev-pay-secret         # 支付回调验签，为空则回调一律 5001
```

**启动：**

```bash
cd ruoyi-vue-pro
mvn -pl yudao-module-mate -am -DskipTests install     # 首次
cd yudao-server
mvn spring-boot:run -Dspring-boot.run.profiles=local
```

**验证服务：**

```bash
curl http://127.0.0.1:48080/actuator/health
curl http://127.0.0.1:48080/v3/api-docs -o contract/openapi.yaml   # 导出字段级契约
```

接口文档：<http://127.0.0.1:48080/doc.html>

## 常见问题

| 现象 | 原因 / 处理 |
| --- | --- |
| `failed to resolve reference ... registry-1.docker.io` | 镜像源不通。已在 `~/.docker/daemon.json` 配了 `registry-mirrors`，改完需重启 Docker Desktop |
| `mysql: healthy` 但表是空的 | 初始化只跑一次。`down -v` 清空数据卷后重启 |
| 端口 3307 被占用 | 换端口：`MYSQL_PORT=3308 docker compose ... up -d`，同步改 yaml |
| 后端报 `Access denied` | 确认 `password: ''`（空字符串，不是省略该行） |
| Redis 连接失败 | 本环境 Redis **无密码**，yaml 里不要配 `password` |

## 为什么单独一份 compose

`docker-compose.yml` 是全栈部署版：需要先 `mvn package` 生成 `yudao-server.jar`，
还要前端 `web/dist` 产物，才能起 `yudao-server` 和 `web` 两个服务。
开发调试阶段用不上那套，只起依赖更轻、启动更快。