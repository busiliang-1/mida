package cn.iocoder.yudao.module.mate.job.trade;

import cn.iocoder.yudao.module.mate.service.goods.GoodsService;
import cn.iocoder.yudao.module.mate.service.trade.MemberOrderService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * M4/M7 支付超时关闭：每分钟把"待支付且已过 pay_deadline"的订单置为关闭。
 * <p>
 * 会员订单 3 分钟未支付 → status=5 已失效；
 * 二手订单 3 分钟未支付 → status=4 已超时关闭，并把商品从"锁定"放回"在售"。
 * 关闭全部走 CAS（WHERE status = 待支付），因此与用户支付并发时不会关闭已付款的单。
 */
@Slf4j
@Component
public class OrderTimeoutJob {

    @Resource
    private MemberOrderService memberOrderService;
    @Resource
    private GoodsService goodsService;

    @Scheduled(cron = "0 * * * * ?")
    public void closeTimeoutOrders() {
        int memberClosed = memberOrderService.closeTimeoutOrders();
        int goodsClosed = goodsService.closeTimeoutOrders();
        if (memberClosed > 0 || goodsClosed > 0) {
            log.info("[closeTimeoutOrders][会员关闭 {} 笔，二手关闭 {} 笔]", memberClosed, goodsClosed);
        }
    }
}
