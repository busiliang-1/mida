SET NAMES utf8mb4;

-- M13 觅搭后台权限点 + 三个审核员角色（幂等，可重复执行）
--
-- 为什么需要（B-1 的后续）：
--   mate 后台 9 个接口都带 @PreAuthorize('mate:xxx')，但库里没有任何 mate:* 权限菜单。
--   芋道 hasAnyPermissions 先按权限标识查菜单（MenuMapper.selectListByPermission），
--   查不到 → 角色没有该菜单 → 非超管一律 403，只有 super_admin 被放行。
--   结果：除 admin 外，任何后台账号都调不了风控 / 需求审核 / 认证审核。
--
-- 补什么：
--   1 个隐藏父目录（只用来把权限点挂起来，visible=0，不进菜单显示）
--   + 9 个权限点（type=3 按钮权限，不显示在菜单里）
--   + 3 个自定义角色（风控 / 需求 / 认证 审核员）
--   + 角色 → 权限点授权
--
-- 幂等写法：全部 INSERT IGNORE + 「反连接」（LEFT JOIN ... IS NULL）或 WHERE NOT EXISTS，
--   重放不会写重复行；不改、不删任何存量行（system_menu / system_role 都没有唯一索引，
--   单靠 INSERT IGNORE 去不了重，必须显式守卫）。
--   演示账号不在本迁移里（见 sql/demo/reviewer_accounts.sql）：迁移只建角色，不建人。

-- ============================================================ 1) 隐藏父目录
SET @mate_parent := (SELECT `id` FROM `system_menu`
                     WHERE `name` = '觅搭业务权限' AND `deleted` = b'0' ORDER BY `id` LIMIT 1);

INSERT IGNORE INTO `system_menu`
  (`name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`,
   `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`)
SELECT '觅搭业务权限', '', 1, 100, 0, '/mate', '', '', '', 0, b'0', b'0', b'0', '1', NOW(), '1', NOW(), b'0'
FROM DUAL
WHERE @mate_parent IS NULL;

SET @mate_parent := (SELECT `id` FROM `system_menu`
                     WHERE `name` = '觅搭业务权限' AND `deleted` = b'0' ORDER BY `id` LIMIT 1);

-- ============================================================ 2) 9 个权限点（type=3，不进菜单显示）

SET @p := (SELECT `id` FROM `system_menu` WHERE `permission` = 'mate:risk:query' AND `deleted` = b'0' LIMIT 1);

INSERT IGNORE INTO `system_menu`
  (`name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`,
   `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`)
SELECT '风控-举报队列与风险事件', 'mate:risk:query', 3, 1, @mate_parent, '', '', '', '', 0, b'0', b'0', b'0', '1', NOW(), '1', NOW(), b'0'
FROM DUAL
WHERE @p IS NULL AND @mate_parent IS NOT NULL;

SET @p := (SELECT `id` FROM `system_menu` WHERE `permission` = 'mate:risk:review' AND `deleted` = b'0' LIMIT 1);

INSERT IGNORE INTO `system_menu`
  (`name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`,
   `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`)
SELECT '风控-处置举报', 'mate:risk:review', 3, 2, @mate_parent, '', '', '', '', 0, b'0', b'0', b'0', '1', NOW(), '1', NOW(), b'0'
FROM DUAL
WHERE @p IS NULL AND @mate_parent IS NOT NULL;

SET @p := (SELECT `id` FROM `system_menu` WHERE `permission` = 'mate:risk:blacklist' AND `deleted` = b'0' LIMIT 1);

INSERT IGNORE INTO `system_menu`
  (`name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`,
   `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`)
SELECT '风控-黑名单增删', 'mate:risk:blacklist', 3, 3, @mate_parent, '', '', '', '', 0, b'0', b'0', b'0', '1', NOW(), '1', NOW(), b'0'
FROM DUAL
WHERE @p IS NULL AND @mate_parent IS NOT NULL;

SET @p := (SELECT `id` FROM `system_menu` WHERE `permission` = 'mate:risk:audit' AND `deleted` = b'0' LIMIT 1);

INSERT IGNORE INTO `system_menu`
  (`name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`,
   `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`)
SELECT '风控-敏感词测试与热加载', 'mate:risk:audit', 3, 4, @mate_parent, '', '', '', '', 0, b'0', b'0', b'0', '1', NOW(), '1', NOW(), b'0'
FROM DUAL
WHERE @p IS NULL AND @mate_parent IS NOT NULL;

SET @p := (SELECT `id` FROM `system_menu` WHERE `permission` = 'mate:risk:score' AND `deleted` = b'0' LIMIT 1);

INSERT IGNORE INTO `system_menu`
  (`name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`,
   `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`)
SELECT '风控-风险评分', 'mate:risk:score', 3, 5, @mate_parent, '', '', '', '', 0, b'0', b'0', b'0', '1', NOW(), '1', NOW(), b'0'
FROM DUAL
WHERE @p IS NULL AND @mate_parent IS NOT NULL;

SET @p := (SELECT `id` FROM `system_menu` WHERE `permission` = 'mate:demand:query' AND `deleted` = b'0' LIMIT 1);

INSERT IGNORE INTO `system_menu`
  (`name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`,
   `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`)
SELECT '需求-审核队列', 'mate:demand:query', 3, 6, @mate_parent, '', '', '', '', 0, b'0', b'0', b'0', '1', NOW(), '1', NOW(), b'0'
FROM DUAL
WHERE @p IS NULL AND @mate_parent IS NOT NULL;

SET @p := (SELECT `id` FROM `system_menu` WHERE `permission` = 'mate:demand:review' AND `deleted` = b'0' LIMIT 1);

INSERT IGNORE INTO `system_menu`
  (`name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`,
   `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`)
SELECT '需求-审核通过驳回', 'mate:demand:review', 3, 7, @mate_parent, '', '', '', '', 0, b'0', b'0', b'0', '1', NOW(), '1', NOW(), b'0'
FROM DUAL
WHERE @p IS NULL AND @mate_parent IS NOT NULL;

SET @p := (SELECT `id` FROM `system_menu` WHERE `permission` = 'mate:auth-record:query' AND `deleted` = b'0' LIMIT 1);

INSERT IGNORE INTO `system_menu`
  (`name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`,
   `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`)
SELECT '认证-审核队列', 'mate:auth-record:query', 3, 8, @mate_parent, '', '', '', '', 0, b'0', b'0', b'0', '1', NOW(), '1', NOW(), b'0'
FROM DUAL
WHERE @p IS NULL AND @mate_parent IS NOT NULL;

SET @p := (SELECT `id` FROM `system_menu` WHERE `permission` = 'mate:auth-record:review' AND `deleted` = b'0' LIMIT 1);

INSERT IGNORE INTO `system_menu`
  (`name`, `permission`, `type`, `sort`, `parent_id`, `path`, `icon`, `component`, `component_name`,
   `status`, `visible`, `keep_alive`, `always_show`, `creator`, `create_time`, `updater`, `update_time`, `deleted`)
SELECT '认证-审核通过驳回', 'mate:auth-record:review', 3, 9, @mate_parent, '', '', '', '', 0, b'0', b'0', b'0', '1', NOW(), '1', NOW(), b'0'
FROM DUAL
WHERE @p IS NULL AND @mate_parent IS NOT NULL;


-- ============================================================ 3) 3 个审核员角色（type=2 自定义，tenant_id=1）

SET @r := (SELECT `id` FROM `system_role` WHERE `code` = 'mate_risk_reviewer' AND `deleted` = b'0' LIMIT 1);

INSERT IGNORE INTO `system_role`
  (`name`, `code`, `sort`, `data_scope`, `data_scope_dept_ids`, `status`, `type`, `remark`,
   `creator`, `create_time`, `updater`, `update_time`, `deleted`, `tenant_id`)
SELECT '风控审核员', 'mate_risk_reviewer', 10, 1, '', 0, 2, 'M13：风控审核（举报/黑名单/敏感词/评分）', '1', NOW(), '1', NOW(), b'0', 1
FROM DUAL
WHERE @r IS NULL;

SET @r := (SELECT `id` FROM `system_role` WHERE `code` = 'mate_demand_reviewer' AND `deleted` = b'0' LIMIT 1);

INSERT IGNORE INTO `system_role`
  (`name`, `code`, `sort`, `data_scope`, `data_scope_dept_ids`, `status`, `type`, `remark`,
   `creator`, `create_time`, `updater`, `update_time`, `deleted`, `tenant_id`)
SELECT '需求审核员', 'mate_demand_reviewer', 10, 1, '', 0, 2, 'M13：搭子需求审核', '1', NOW(), '1', NOW(), b'0', 1
FROM DUAL
WHERE @r IS NULL;

SET @r := (SELECT `id` FROM `system_role` WHERE `code` = 'mate_auth_reviewer' AND `deleted` = b'0' LIMIT 1);

INSERT IGNORE INTO `system_role`
  (`name`, `code`, `sort`, `data_scope`, `data_scope_dept_ids`, `status`, `type`, `remark`,
   `creator`, `create_time`, `updater`, `update_time`, `deleted`, `tenant_id`)
SELECT '认证审核员', 'mate_auth_reviewer', 10, 1, '', 0, 2, 'M13：实名/学校认证审核', '1', NOW(), '1', NOW(), b'0', 1
FROM DUAL
WHERE @r IS NULL;


-- ============================================================ 4) 角色 → 权限点授权

SET @role_risk := (SELECT `id` FROM `system_role` WHERE `code` = 'mate_risk_reviewer' AND `deleted` = b'0' ORDER BY `id` LIMIT 1);

INSERT IGNORE INTO `system_role_menu`
  (`role_id`, `menu_id`, `creator`, `create_time`, `updater`, `update_time`, `deleted`, `tenant_id`)
SELECT @role_risk, m.`id`, '1', NOW(), '1', NOW(), b'0', 1
FROM `system_menu` m
LEFT JOIN `system_role_menu` rm
       ON rm.`role_id` = @role_risk AND rm.`menu_id` = m.`id` AND rm.`deleted` = b'0'
WHERE m.`deleted` = b'0'
  AND (m.`permission` IN ('mate:risk:query', 'mate:risk:review', 'mate:risk:blacklist', 'mate:risk:audit', 'mate:risk:score') OR m.`id` = @mate_parent)
  AND rm.`id` IS NULL;

SET @role_demand := (SELECT `id` FROM `system_role` WHERE `code` = 'mate_demand_reviewer' AND `deleted` = b'0' ORDER BY `id` LIMIT 1);

INSERT IGNORE INTO `system_role_menu`
  (`role_id`, `menu_id`, `creator`, `create_time`, `updater`, `update_time`, `deleted`, `tenant_id`)
SELECT @role_demand, m.`id`, '1', NOW(), '1', NOW(), b'0', 1
FROM `system_menu` m
LEFT JOIN `system_role_menu` rm
       ON rm.`role_id` = @role_demand AND rm.`menu_id` = m.`id` AND rm.`deleted` = b'0'
WHERE m.`deleted` = b'0'
  AND (m.`permission` IN ('mate:demand:query', 'mate:demand:review') OR m.`id` = @mate_parent)
  AND rm.`id` IS NULL;

SET @role_auth := (SELECT `id` FROM `system_role` WHERE `code` = 'mate_auth_reviewer' AND `deleted` = b'0' ORDER BY `id` LIMIT 1);

INSERT IGNORE INTO `system_role_menu`
  (`role_id`, `menu_id`, `creator`, `create_time`, `updater`, `update_time`, `deleted`, `tenant_id`)
SELECT @role_auth, m.`id`, '1', NOW(), '1', NOW(), b'0', 1
FROM `system_menu` m
LEFT JOIN `system_role_menu` rm
       ON rm.`role_id` = @role_auth AND rm.`menu_id` = m.`id` AND rm.`deleted` = b'0'
WHERE m.`deleted` = b'0'
  AND (m.`permission` IN ('mate:auth-record:query', 'mate:auth-record:review') OR m.`id` = @mate_parent)
  AND rm.`id` IS NULL;

-- ============================================================ 自检：三个角色各应拿到自己的权限点
SELECT r.`code` AS role_code, COUNT(rm.`id`) AS granted
FROM `system_role` r
LEFT JOIN `system_role_menu` rm ON rm.`role_id` = r.`id` AND rm.`deleted` = b'0'
WHERE r.`code` IN ('mate_risk_reviewer', 'mate_demand_reviewer', 'mate_auth_reviewer') AND r.`deleted` = b'0'
GROUP BY r.`code`;
