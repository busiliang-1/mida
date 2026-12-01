-- ============================================================
-- M9 收口：wallet_flow.transfer_id 允许为空
--
-- 背景：M4__trade.sql 把 wallet_flow.transfer_id 定义成 NOT NULL（"关联转账单"），
-- 但钱包充值（POST /api/v1/wallet/recharges）写流水时并没有转账单可关联，
-- 插入直接报 "Field 'transfer_id' doesn't have a default value" → 充值 500。
-- 充值资金流水天然没有 transfer_id，语义上就该是 NULL，而不是拿 0 冒充一个不存在的转账单。
-- ============================================================

ALTER TABLE `wallet_flow`
  MODIFY COLUMN `transfer_id` BIGINT NULL COMMENT '关联转账单；充值时无转账单为 NULL';
