package cn.iocoder.yudao.module.mate.service.trade;

import cn.iocoder.yudao.module.mate.framework.web.CursorPage;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 支付中心：所有"要用户掏钱"的动作统一走这里。
 *
 * 设计要点：
 * 1. 支付密码只在这里校验一次，各业务（会员、增值、二手、充值、转账）不再各写一套；
 * 2. 支付成功后立即生效（不产生"待支付"中间态卡住用户），同时写一条支付流水，
 *    用户在"支付记录"里能查到每一笔；
 * 3. 订单侧仍有 3 分钟支付截止：超时由定时任务关闭，商品/权益都不会被占死。
 */
public interface PaymentService {

    /** 支付订单：orderNo 可以是会员/增值/二手/充值任一单号 */
    PayResult pay(Long userId, String orderNo, String payPassword);

    /** 钱包充值：建单 + 校验支付密码 + 立即入账（一步完成，无待支付态） */
    RechargeResult recharge(Long userId, BigDecimal amount, String payPassword, String idempotencyKey);

    /** 支付记录（游标分页） */
    CursorPage<PayRecord> listRecords(Long userId, String cursor, int size);

    /** 支付前展示：金额、标题、状态、剩余支付时间 */
    PayableOrder getPayable(Long userId, String orderNo);

    record PayResult(String orderNo, String payNo, BigDecimal amount, Integer orderStatus, String title) {
    }

    record RechargeResult(String rechargeNo, BigDecimal amount, BigDecimal available, String payNo) {
    }

    record PayRecord(String payNo, String orderNo, Integer orderType, String title,
                     BigDecimal amount, LocalDateTime paidAt) {
    }

    record PayableOrder(String orderNo, String title, BigDecimal amount, Integer orderType,
                        Integer status, LocalDateTime payDeadline) {
    }
}
