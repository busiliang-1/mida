-- QQ 邮箱登录：给 C 端用户增加邮箱绑定字段
-- 邮箱允许为空，唯一索引允许多个 NULL，不影响存量手机号账号。
SET NAMES utf8mb4;

ALTER TABLE `sys_user`
  ADD COLUMN `email_cipher` VARCHAR(128) NULL COMMENT 'QQ邮箱AES密文' AFTER `phone_hash`,
  ADD COLUMN `email_hash` CHAR(64) NULL COMMENT 'QQ邮箱HMAC-SHA256,等值查询' AFTER `email_cipher`,
  ADD UNIQUE KEY `uk_email_hash` (`email_hash`);
