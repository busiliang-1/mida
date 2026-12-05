-- QQ 邮箱登录：给 C 端用户增加邮箱绑定字段
-- 邮箱允许为空，唯一索引允许多个 NULL，不影响存量手机号账号。
--
-- 可重复执行：列已存在时整条 ALTER 跳过。MySQL 8.0 起 DDL 是原子的，
-- 一条多子句 ALTER 要么全生效要么全不生效，所以判一列即可代表这一组。
-- （为什么要判：存量库补迁移时脚本会被重放，不能一跑就 Duplicate column 中断。）
SET NAMES utf8mb4;

SET @has_email_cipher := (
  SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_user' AND COLUMN_NAME = 'email_cipher'
);
SET @ddl := IF(@has_email_cipher = 0,
  'ALTER TABLE `sys_user`
     ADD COLUMN `email_cipher` VARCHAR(128) NULL COMMENT ''QQ邮箱AES密文'' AFTER `phone_hash`,
     ADD COLUMN `email_hash` CHAR(64) NULL COMMENT ''QQ邮箱HMAC-SHA256,等值查询'' AFTER `email_cipher`,
     ADD UNIQUE KEY `uk_email_hash` (`email_hash`)',
  'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
