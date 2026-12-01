package cn.iocoder.yudao.module.mate.enums.goods;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * M7 二手订单状态机（接入支付后）。
 *
 * <pre>
 * 0待支付 ──支付成功──> 1已支付待交付 ──卖家发货──> 5已发货 ──买家确认──> 2已完成
 *    │                        └────────── 买家确认(线下自提) ──────────┘
 *    ├──用户取消──> 3已取消
 *    └──超时 3 分钟──> 4已超时关闭
 * </pre>
 *
 * 已支付的订单不允许取消（只能走收货），否则会出现"付了钱又取消"的退款口子；
 * 取消/超时都会把 goods_item 从"已锁定"放回"在售"，否则商品会永远卡住没人能买。
 */
@Getter
@AllArgsConstructor
public enum GoodsOrderStatusEnum {

    WAIT_PAY(0, "待支付"),
    PAID(1, "已支付待交付"),
    COMPLETED(2, "已完成"),
    CANCELLED(3, "已取消"),
    TIMEOUT(4, "已超时关闭"),
    DELIVERED(5, "已发货");

    private static final Map<Integer, Set<Integer>> TRANSITIONS = Map.of(
            0, Set.of(1, 3, 4),
            1, Set.of(2, 5),
            5, Set.of(2),
            2, Set.of(),
            3, Set.of(),
            4, Set.of());

    private final Integer status;
    private final String name;

    public static GoodsOrderStatusEnum of(Integer status) {
        return Arrays.stream(values()).filter(e -> Objects.equals(e.status, status)).findFirst().orElse(null);
    }

    public static boolean canTransition(Integer from, Integer to) {
        return TRANSITIONS.getOrDefault(from, Set.of()).contains(to);
    }

    /** 是否仍占用商品（待支付到交付完成之间，商品不能卖给别人） */
    public static boolean isOccupying(Integer status) {
        return Objects.equals(status, WAIT_PAY.status) || Objects.equals(status, PAID.status)
                || Objects.equals(status, DELIVERED.status);
    }
}
