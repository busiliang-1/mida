SET NAMES utf8mb4;

-- 演示账号（可选脚本，不属于迁移链，run-migrations.sh 不会执行它）
--
-- 用途：给 M13 建的三个审核员角色各配一个演示账号，方便答辩/演示「角色权限隔离」。
-- 依赖：先执行过 sql/mate/M13__mate_permission_menu.sql（角色必须已存在）。
--
-- 账号名只用数字+字母：芋道登录接口对账号做了「数字以及字母」校验，下划线会被拒（踩过）。
-- 密码：直接复用 admin 的密码哈希（不把哈希写进仓库），所以演示账号的密码 = admin 的密码。
--   ⚠️ 仅用于实训演示；真实部署请删掉这些账号或改密码。
--
-- 幂等：全部 INSERT IGNORE + 反连接/WHERE NOT EXISTS，可重复执行。
--
-- 用法：
--   mysql --default-character-set=utf8mb4 -u root -p ruoyi-vue-pro \
--         < ruoyi-vue-pro/sql/demo/reviewer_accounts.sql

SET @demo_pwd := (SELECT `password` FROM `system_users`
                  WHERE `username` = 'admin' AND `deleted` = b'0' ORDER BY `id` LIMIT 1);

-- ============================================================ 1) 三个演示账号
-- 账号名不带下划线；角色 code 保持 M13 里的 mate_*_reviewer 不变
SET @u := (SELECT `id` FROM `system_users` WHERE `username` = 'riskreviewer' AND `deleted` = b'0' LIMIT 1);

INSERT IGNORE INTO `system_users`
  (`username`, `password`, `nickname`, `remark`, `dept_id`, `post_ids`, `status`,
   `creator`, `create_time`, `updater`, `update_time`, `deleted`, `tenant_id`)
SELECT 'riskreviewer', @demo_pwd, '风控审核员(演示)', '演示账号，密码同 admin', 103, '[1]', 0,
       '1', NOW(), '1', NOW(), b'0', 1
FROM DUAL
WHERE @u IS NULL AND @demo_pwd IS NOT NULL;

SET @u := (SELECT `id` FROM `system_users` WHERE `username` = 'demandreviewer' AND `deleted` = b'0' LIMIT 1);

INSERT IGNORE INTO `system_users`
  (`username`, `password`, `nickname`, `remark`, `dept_id`, `post_ids`, `status`,
   `creator`, `create_time`, `updater`, `update_time`, `deleted`, `tenant_id`)
SELECT 'demandreviewer', @demo_pwd, '需求审核员(演示)', '演示账号，密码同 admin', 103, '[1]', 0,
       '1', NOW(), '1', NOW(), b'0', 1
FROM DUAL
WHERE @u IS NULL AND @demo_pwd IS NOT NULL;

SET @u := (SELECT `id` FROM `system_users` WHERE `username` = 'authreviewer' AND `deleted` = b'0' LIMIT 1);

INSERT IGNORE INTO `system_users`
  (`username`, `password`, `nickname`, `remark`, `dept_id`, `post_ids`, `status`,
   `creator`, `create_time`, `updater`, `update_time`, `deleted`, `tenant_id`)
SELECT 'authreviewer', @demo_pwd, '认证审核员(演示)', '演示账号，密码同 admin', 103, '[1]', 0,
       '1', NOW(), '1', NOW(), b'0', 1
FROM DUAL
WHERE @u IS NULL AND @demo_pwd IS NOT NULL;

-- ============================================================ 2) 账号 → 角色绑定
INSERT IGNORE INTO `system_user_role`
  (`user_id`, `role_id`, `creator`, `create_time`, `updater`, `update_time`, `deleted`, `tenant_id`)
SELECT u.`id`, r.`id`, '1', NOW(), '1', NOW(), b'0', 1
FROM `system_users` u
JOIN `system_role` r ON r.`code` = 'mate_risk_reviewer' AND r.`deleted` = b'0'
LEFT JOIN `system_user_role` ur
       ON ur.`user_id` = u.`id` AND ur.`role_id` = r.`id` AND ur.`deleted` = b'0'
WHERE u.`username` = 'riskreviewer' AND u.`deleted` = b'0' AND ur.`id` IS NULL;

INSERT IGNORE INTO `system_user_role`
  (`user_id`, `role_id`, `creator`, `create_time`, `updater`, `update_time`, `deleted`, `tenant_id`)
SELECT u.`id`, r.`id`, '1', NOW(), '1', NOW(), b'0', 1
FROM `system_users` u
JOIN `system_role` r ON r.`code` = 'mate_demand_reviewer' AND r.`deleted` = b'0'
LEFT JOIN `system_user_role` ur
       ON ur.`user_id` = u.`id` AND ur.`role_id` = r.`id` AND ur.`deleted` = b'0'
WHERE u.`username` = 'demandreviewer' AND u.`deleted` = b'0' AND ur.`id` IS NULL;

INSERT IGNORE INTO `system_user_role`
  (`user_id`, `role_id`, `creator`, `create_time`, `updater`, `update_time`, `deleted`, `tenant_id`)
SELECT u.`id`, r.`id`, '1', NOW(), '1', NOW(), b'0', 1
FROM `system_users` u
JOIN `system_role` r ON r.`code` = 'mate_auth_reviewer' AND r.`deleted` = b'0'
LEFT JOIN `system_user_role` ur
       ON ur.`user_id` = u.`id` AND ur.`role_id` = r.`id` AND ur.`deleted` = b'0'
WHERE u.`username` = 'authreviewer' AND u.`deleted` = b'0' AND ur.`id` IS NULL;

-- ============================================================ 自检：三个账号应各绑一个角色
SELECT u.`username`, r.`name` AS role_name, r.`code` AS role_code
FROM `system_users` u
JOIN `system_user_role` ur ON ur.`user_id` = u.`id` AND ur.`deleted` = b'0'
JOIN `system_role` r ON r.`id` = ur.`role_id` AND r.`deleted` = b'0'
WHERE u.`username` IN ('riskreviewer', 'demandreviewer', 'authreviewer') AND u.`deleted` = b'0'
ORDER BY u.`username`;
