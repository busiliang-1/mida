-- M11：信用分体系（明细 + 加减分规则），参考芝麻信用的"分数 + 变动记录"结构
-- 分数本体在 sys_user.credit_score（注册 0，学校认证通过 600），这里只存变动流水。

CREATE TABLE IF NOT EXISTS `mate_credit_log` (
  `id`          BIGINT       NOT NULL COMMENT '雪花主键',
  `user_id`     BIGINT       NOT NULL COMMENT '用户编号',
  `delta`       INT          NOT NULL COMMENT '本次变化（正加负减）',
  `after_score` INT          NOT NULL COMMENT '变化后的分数',
  `biz_type`    VARCHAR(32)  NOT NULL COMMENT '业务类型：AUTH/TRADE_DONE/PAY_FROZEN/REPORT_CONFIRMED/ORDER_TIMEOUT',
  `reason`      VARCHAR(128) NOT NULL COMMENT '展示给用户的说明',
  `creator`     VARCHAR(64)  NULL DEFAULT '' COMMENT '创建者',
  `create_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater`     VARCHAR(64)  NULL DEFAULT '' COMMENT '更新者',
  `update_time` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted`     BIT(1)       NOT NULL DEFAULT b'0' COMMENT '逻辑删除',
  PRIMARY KEY (`id`),
  KEY `idx_user_id` (`user_id`, `id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='信用分变动明细';
