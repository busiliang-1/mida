-- M10：群聊管理（建群名 / 拉人 / 踢人 / 改名 / 退群 / 解散）
-- im_session 只有编号没有名字，前端只能拿需求标题当群名，用户改不了；
-- im_session_member.role 早已有 1=群主 0=普通成员，本次复用它做管理权限。

SET @has_name := (
  SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'im_session' AND COLUMN_NAME = 'name'
);
SET @ddl := IF(@has_name = 0,
  'ALTER TABLE `im_session` ADD COLUMN `name` VARCHAR(64) NULL COMMENT ''群名称（仅群聊，单聊为空）'' AFTER `type`',
  'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- demand_id 已有 idx_demand，这里不再重复建索引。
