-- M12：实名信息留痕（脱敏）
-- 认证页要像微信实名那样"认证后展示姓名/证件号（打码）并且不能直接改"，
-- 但 auth_record 原来只存 material_digest，前端拿不到任何可展示的要素。
-- 这里补两列脱敏值：只存 张*、110123********1234 这种形态，不存明文，泄露也还原不出原件。

SET @has_real_name_mask := (
  SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'auth_record' AND COLUMN_NAME = 'real_name_mask'
);
SET @ddl := IF(@has_real_name_mask = 0,
  'ALTER TABLE `auth_record` ADD COLUMN `real_name_mask` VARCHAR(32) NULL COMMENT ''脱敏姓名，如 张*'' AFTER `material_digest`',
  'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @has_id_card_mask := (
  SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'auth_record' AND COLUMN_NAME = 'id_card_mask'
);
SET @ddl := IF(@has_id_card_mask = 0,
  'ALTER TABLE `auth_record` ADD COLUMN `id_card_mask` VARCHAR(32) NULL COMMENT ''脱敏证件号，如 110123********1234'' AFTER `real_name_mask`',
  'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
