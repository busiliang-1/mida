-- ============================================================================
-- M8 闭环补丁：支付密码 / 密码登录 / 钱包充值 / 二手支付状态机 / 需求过期提醒
-- 依赖：M1__auth.sql、M1__auth_email_login.sql、M2__match.sql、M4__trade.sql、M7__goods.sql
--
-- 可重复执行：每条 ADD COLUMN 前先查 information_schema，已存在则跳过。
-- 为什么必须幂等：本文件是"对存量库补列"的增量脚本，遗漏一次就会让
-- goods_item 少 4 列、整个二手集市 500（Unknown column 'original_price'）。
-- 幂等之后，"把所有 M*.sql 按顺序重放一遍"就是安全的补救动作，
-- 不需要删库重来，也不会因为半途中断而卡死。
-- ============================================================================
SET NAMES utf8mb4;

-- ---------------------------------------------------------------------------
-- 1. 用户：登录密码 + 支付密码
--    密码只存加盐摘要，永不落明文；支付密码单独一列，与登录密码互不复用。
--    credit_score 默认改为 0：未认证没有分，学生认证通过后由审核流程写 600。
-- ---------------------------------------------------------------------------
SET @has_password := (
  SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_user' AND COLUMN_NAME = 'password'
);
SET @ddl := IF(@has_password = 0,
  'ALTER TABLE `sys_user`
     ADD COLUMN `password` VARCHAR(64) NULL COMMENT ''登录密码SHA256(手机号+密码+盐),NULL=未设密码'' AFTER `email_hash`,
     ADD COLUMN `password_updated_at` DATETIME NULL COMMENT ''登录密码更新时间'' AFTER `password`,
     ADD COLUMN `pay_password` VARCHAR(64) NULL COMMENT ''支付密码SHA256(用户ID+密码+盐),NULL=未设'' AFTER `password_updated_at`,
     ADD COLUMN `pay_password_updated_at` DATETIME NULL COMMENT ''支付密码更新时间'' AFTER `pay_password`,
     MODIFY COLUMN `credit_score` INT NOT NULL DEFAULT 0 COMMENT ''信用分,未认证为0,学生认证通过置600''',
  'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- ---------------------------------------------------------------------------
-- 2. 二手商品：前端发布表单需要 原价 / 成色 / 交易城市 / 浏览量
--    condition 是 MySQL 保留字，列名用 item_condition，DO 用 @TableField 映射。
--    images 放开 NOT NULL：没传图也要能发，卡片降级为纯文字。
-- ---------------------------------------------------------------------------
SET @has_original_price := (
  SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'goods_item' AND COLUMN_NAME = 'original_price'
);
SET @ddl := IF(@has_original_price = 0,
  'ALTER TABLE `goods_item`
     ADD COLUMN `original_price` DECIMAL(12,2) NULL COMMENT ''原价,可空'' AFTER `price`,
     ADD COLUMN `item_condition` VARCHAR(16) NULL COMMENT ''成色:全新/九成新/七成新/有使用痕迹'' AFTER `category`,
     ADD COLUMN `city_code` VARCHAR(12) NULL COMMENT ''交易城市行政区划码'' AFTER `item_condition`,
     ADD COLUMN `view_count` INT NOT NULL DEFAULT 0 COMMENT ''浏览量'' AFTER `status`,
     MODIFY COLUMN `images` JSON NULL COMMENT ''图片object_key列表,可空(无图降级为纯文字卡)'',
     ADD KEY `idx_city_status` (`city_code`, `status`)',
  'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- ---------------------------------------------------------------------------
-- 3. 二手订单：接入支付 → 待支付/已支付/已完成/已取消/已超时
--    0待支付 1已支付待交付 2已完成 3已取消(用户主动) 4已超时关闭
-- ---------------------------------------------------------------------------
SET @has_pay_deadline := (
  SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'goods_order' AND COLUMN_NAME = 'pay_deadline'
);
SET @ddl := IF(@has_pay_deadline = 0,
  'ALTER TABLE `goods_order`
     MODIFY COLUMN `status` TINYINT NOT NULL DEFAULT 0
       COMMENT ''0待支付1已支付待交付2已完成3已取消4已超时关闭'',
     ADD COLUMN `pay_deadline` DATETIME NULL COMMENT ''支付截止时间,超时自动关闭'' AFTER `status`,
     ADD COLUMN `pay_no` VARCHAR(64) NULL COMMENT ''支付流水号'' AFTER `pay_deadline`,
     ADD COLUMN `paid_at` DATETIME NULL COMMENT ''支付完成时间'' AFTER `pay_no`,
     ADD COLUMN `cancel_reason` VARCHAR(64) NULL COMMENT ''取消原因'' AFTER `paid_at`,
     ADD KEY `idx_status_deadline` (`status`, `pay_deadline`)',
  'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- ---------------------------------------------------------------------------
-- 4. 会员/增值订单：同样需要支付截止时间（3 分钟未支付自动关闭）
-- ---------------------------------------------------------------------------
SET @has_member_pay_deadline := (
  SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'member_order' AND COLUMN_NAME = 'pay_deadline'
);
SET @ddl := IF(@has_member_pay_deadline = 0,
  'ALTER TABLE `member_order`
     ADD COLUMN `pay_deadline` DATETIME NULL COMMENT ''支付截止时间,超时置5已失效'' AFTER `status`,
     ADD KEY `idx_status_deadline` (`status`, `pay_deadline`)',
  'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- ---------------------------------------------------------------------------
-- 5. 支付流水（用户端可见的"支付记录"，与回调表 trade_pay_notify 分开）
--    回调表记录机构通知，流水表记录"我方认定的一笔支付"，幂等键 pay_no。
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `trade_pay_record` (
  `pay_id`      BIGINT        NOT NULL COMMENT '雪花主键',
  `pay_no`      VARCHAR(64)   NOT NULL COMMENT '支付流水号,唯一',
  `order_no`    VARCHAR(32)   NOT NULL COMMENT '业务订单号',
  `order_type`  TINYINT       NOT NULL COMMENT '1会员2增值3二手4充值',
  `user_id`     BIGINT        NOT NULL COMMENT '付款人',
  `amount`      DECIMAL(12,2) NOT NULL COMMENT '支付金额',
  `channel`     VARCHAR(16)   NOT NULL DEFAULT 'MOCK' COMMENT '支付渠道',
  `status`      TINYINT       NOT NULL DEFAULT 1 COMMENT '1成功0失败',
  `title`       VARCHAR(64)   NULL COMMENT '订单标题快照',
  `paid_at`     DATETIME      NOT NULL COMMENT '支付时间',
  `creator`     VARCHAR(64)   NULL DEFAULT '' COMMENT '创建者',
  `create_time` DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater`     VARCHAR(64)   NULL DEFAULT '' COMMENT '更新者',
  `update_time` DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted`     BIT(1)        NOT NULL DEFAULT b'0' COMMENT '逻辑删除',
  PRIMARY KEY (`pay_id`),
  UNIQUE KEY `uk_pay_no` (`pay_no`),
  UNIQUE KEY `uk_order_no` (`order_no`),
  KEY `idx_user_paid` (`user_id`, `paid_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='支付流水表';

-- ---------------------------------------------------------------------------
-- 6. 钱包充值单
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `wallet_recharge` (
  `recharge_id` BIGINT        NOT NULL COMMENT '雪花主键',
  `recharge_no` VARCHAR(32)   NOT NULL COMMENT '充值单号,幂等键',
  `user_id`     BIGINT        NOT NULL COMMENT '充值用户',
  `amount`      DECIMAL(12,2) NOT NULL COMMENT '充值金额',
  `status`      TINYINT       NOT NULL DEFAULT 0 COMMENT '0待支付1已到账2已取消',
  `pay_no`      VARCHAR(64)   NULL COMMENT '支付流水号',
  `paid_at`     DATETIME      NULL COMMENT '到账时间',
  `creator`     VARCHAR(64)   NULL DEFAULT '' COMMENT '创建者',
  `create_time` DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  `updater`     VARCHAR(64)   NULL DEFAULT '' COMMENT '更新者',
  `update_time` DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  `deleted`     BIT(1)        NOT NULL DEFAULT b'0' COMMENT '逻辑删除',
  PRIMARY KEY (`recharge_id`),
  UNIQUE KEY `uk_recharge_no` (`recharge_no`),
  KEY `idx_user` (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='钱包充值单';

-- ---------------------------------------------------------------------------
-- 7. 需求单：过期/无人拼单提醒标记（只提醒一次，避免每次扫描重复推）
-- ---------------------------------------------------------------------------
SET @has_remind_flag := (
  SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'mate_demand' AND COLUMN_NAME = 'remind_flag'
);
SET @ddl := IF(@has_remind_flag = 0,
  'ALTER TABLE `mate_demand`
     ADD COLUMN `remind_flag` TINYINT NOT NULL DEFAULT 0 COMMENT ''0未提醒1已提醒(过期/无人拼单)'' AFTER `status`,
     ADD KEY `idx_status_start` (`status`, `start_time`)',
  'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
