-- 觅搭运营配置表（限额/权重/开关等，后台可改）
SET NAMES utf8mb4;
CREATE TABLE IF NOT EXISTS `mate_config` (
  `config_key`   VARCHAR(64)   NOT NULL COMMENT '配置键',
  `config_value` VARCHAR(2000) NOT NULL COMMENT '配置值',
  `remark`       VARCHAR(200)  NULL COMMENT '说明',
  `creator`      VARCHAR(64)   NULL DEFAULT '',
  `create_time`  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updater`      VARCHAR(64)   NULL DEFAULT '',
  `update_time`  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `deleted`      BIT(1)        NOT NULL DEFAULT b'0',
  PRIMARY KEY (`config_key`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='觅搭运营配置';
