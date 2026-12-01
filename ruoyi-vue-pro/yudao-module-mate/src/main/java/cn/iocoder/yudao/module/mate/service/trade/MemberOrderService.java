package cn.iocoder.yudao.module.mate.service.trade;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * M4 会员/增值订单 Service。
 * 支付回调必须与权益发放在同一事务：订单状态更新成功但权益没发，等价于用户付钱没拿到东西。
 */
public interface MemberOrderService {

    List<PackageItem> listPackages();

    CreateOrderResult createMemberOrder(Long userId, Integer packageId, Integer durationMonth, String idempotencyKey);

    CreateOrderResult createValueAddedOrder(Long userId, Integer type, String targetId, String idempotencyKey);

    /** 回调：验签 → event_id 去重 → 改单 + 发权益（同事务） */
    void handleCallback(String signature, CallbackCmd cmd, String rawBody);

    /**
     * 用户主动支付（支付密码已由支付中心校验）：待支付 → 已生效，同事务发权益。
     * 与回调走同一段结算逻辑，避免"回调生效、主动支付不发权益"两条不一致的路径。
     */
    void payByUser(Long userId, String orderNo, String payNo);

    /** 定时任务：关闭超时未支付订单，返回关闭条数 */
    int closeTimeoutOrders();

    Integer getOrderStatus(Long userId, String orderNo);

    /** 我的会员状态（取当前生效的会员订单，未开通 status=0） */
    MemberStatus getMyMembership(Long userId);

    /** 我的会员订单（游标按 order_id 倒序） */
    List<OrderItem> listMyOrders(Long userId, String cursor, int size);

    record MemberStatus(Integer status, String planId, String planName, LocalDateTime expireAt) {
    }

    record OrderItem(Long orderId, String orderNo, Integer packageId, String planName, BigDecimal amount,
                     Integer status, LocalDateTime payDeadline, LocalDateTime paidAt, LocalDateTime createTime) {
    }

    record PackageItem(Integer packageId, String name, Integer months, BigDecimal price,
                       Map<String, String> benefits) {
    }

    record CreateOrderResult(String orderNo, BigDecimal amount, Integer status, String payUrl,
                            LocalDateTime payDeadline) {
    }

    record CallbackCmd(String eventId, String orderNo, String tradeNo, BigDecimal amount,
                       String status, LocalDateTime occurredAt) {
    }
}
