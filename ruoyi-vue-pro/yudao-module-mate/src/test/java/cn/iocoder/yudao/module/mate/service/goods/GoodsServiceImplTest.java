package cn.iocoder.yudao.module.mate.service.goods;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.mate.dal.dataobject.goods.GoodsItemDO;
import cn.iocoder.yudao.module.mate.dal.dataobject.goods.GoodsOrderDO;
import cn.iocoder.yudao.module.mate.dal.mysql.goods.GoodsItemMapper;
import cn.iocoder.yudao.module.mate.dal.mysql.goods.GoodsOrderMapper;
import cn.iocoder.yudao.module.mate.enums.goods.GoodsOrderStatusEnum;
import cn.iocoder.yudao.module.mate.enums.goods.GoodsStatusEnum;
import cn.iocoder.yudao.module.mate.event.GoodsSoldEvent;
import cn.iocoder.yudao.module.mate.service.auth.AuthService;
import cn.iocoder.yudao.module.mate.service.risk.SensitiveWordService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * M7 关键约束单测：
 * 未 L3 挂售 1003、买自己 1004、重复下单 2002、乐观锁抢不到 2002、非法跃迁 2002，
 * 以及接入支付后的"待支付 → 已支付 → 已完成"状态机。
 */
@ExtendWith(MockitoExtension.class)
class GoodsServiceImplTest {

    private static final Long SELLER = 21L;
    private static final Long BUYER = 22L;
    private static final Long GOODS_ID = 7001L;
    private static final Long ORDER_ID = 8001L;

    @Mock
    private GoodsItemMapper goodsItemMapper;
    @Mock
    private GoodsOrderMapper goodsOrderMapper;
    @Mock
    private AuthService authService;
    @Mock
    private SensitiveWordService sensitiveWordService;
    @Mock
    private ApplicationEventPublisher eventPublisher;

    @InjectMocks
    private GoodsServiceImpl goodsService;

    private GoodsItemDO goods(int status, int version) {
        return GoodsItemDO.builder().goodsId(GOODS_ID).sellerId(SELLER).title("二手自行车")
                .category("其他").price(new BigDecimal("120.00")).images(List.of("k1.jpg"))
                .status(status).version(version).build();
    }

    private GoodsService.PublishCmd publishCmd() {
        return new GoodsService.PublishCmd("二手自行车", "其他", new BigDecimal("120.00"),
                new BigDecimal("299.00"), "九成新", "513401", "骑了半年，车况良好", List.of("k1.jpg"));
    }

    @Test
    void publishRequiresL3() {
        when(authService.getAuthLevel(SELLER)).thenReturn(2);
        // 契约要求 L3：L2 应在 assertLevel 处就被拦下，不该走到敏感词校验。
        // 若代码误放行到 assertContentPass，这里的空 mock 会抛 NPE —— 正好暴露"等级校验没生效"。
        lenient().when(sensitiveWordService.match(anyString()))
                .thenReturn(new SensitiveWordService.AuditResult(
                        SensitiveWordService.AuditResult.PASS, java.util.List.of(), 1));

        ServiceException ex = assertThrows(ServiceException.class,
                () -> goodsService.publish(SELLER, publishCmd()));

        assertEquals(1003, ex.getCode(),
                "L2 挂售应被 @RequireAuthLevel(3) 拦下返回 1003（契约 openapi.yaml:450 写的是需 L3）");
        verify(goodsItemMapper, never()).insert(any(GoodsItemDO.class));
    }

    @Test
    void cannotBuyOwnGoods() {
        when(authService.getAuthLevel(SELLER)).thenReturn(3);
        when(goodsItemMapper.selectById(GOODS_ID)).thenReturn(goods(0, 0));

        ServiceException ex = assertThrows(ServiceException.class,
                () -> goodsService.createOrder(SELLER, GOODS_ID, "key-1"));

        assertEquals(1004, ex.getCode());
        verify(goodsItemMapper, never()).lock(anyLong(), any());
    }

    @Test
    void duplicateActiveOrderRejected() {
        when(authService.getAuthLevel(BUYER)).thenReturn(2);
        when(goodsItemMapper.selectById(GOODS_ID)).thenReturn(goods(0, 0));
        when(goodsOrderMapper.selectByNo(anyString())).thenReturn(null);
        when(goodsOrderMapper.countActiveByBuyer(BUYER)).thenReturn(1L);

        ServiceException ex = assertThrows(ServiceException.class,
                () -> goodsService.createOrder(BUYER, GOODS_ID, "key-2"));

        assertEquals(2002, ex.getCode());
    }

    @Test
    void optimisticLockFailureMeansSoldOut() {
        when(authService.getAuthLevel(BUYER)).thenReturn(2);
        when(goodsItemMapper.selectById(GOODS_ID)).thenReturn(goods(0, 3));
        when(goodsOrderMapper.selectByNo(anyString())).thenReturn(null);
        when(goodsOrderMapper.countActiveByBuyer(BUYER)).thenReturn(0L);
        when(goodsItemMapper.lock(GOODS_ID, 3)).thenReturn(0); // 别人先改过 version

        ServiceException ex = assertThrows(ServiceException.class,
                () -> goodsService.createOrder(BUYER, GOODS_ID, "key-3"));

        assertEquals(2002, ex.getCode());
        verify(goodsOrderMapper, never()).insert(any(GoodsOrderDO.class));
    }

    @Test
    void createOrderStartsFromWaitPayWithDeadline() {
        when(authService.getAuthLevel(BUYER)).thenReturn(2);
        when(goodsItemMapper.selectById(GOODS_ID)).thenReturn(goods(0, 0));
        when(goodsOrderMapper.selectByNo(anyString())).thenReturn(null);
        when(goodsOrderMapper.countActiveByBuyer(BUYER)).thenReturn(0L);
        when(goodsItemMapper.lock(GOODS_ID, 0)).thenReturn(1);
        lenient().when(goodsOrderMapper.insert(any(GoodsOrderDO.class))).thenReturn(1);

        GoodsService.OrderResult result = goodsService.createOrder(BUYER, GOODS_ID, "key-4");

        // 下单只锁货不扣款：状态必须是待支付，且带 3 分钟支付截止时间
        assertEquals(GoodsOrderStatusEnum.WAIT_PAY.getStatus(), result.status());
        assertTrue(result.orderNo().startsWith("G"));
        assertNotNull(result.payDeadline());
        assertTrue(result.payDeadline().isAfter(LocalDateTime.now()));
    }

    @Test
    void receiptRejectedWhenOrderCancelled() {
        GoodsOrderDO cancelled = GoodsOrderDO.builder().orderId(ORDER_ID).orderNo("G-1").goodsId(GOODS_ID)
                .buyerId(BUYER).sellerId(SELLER).amount(new BigDecimal("120.00"))
                .status(GoodsOrderStatusEnum.CANCELLED.getStatus()).build();
        when(goodsOrderMapper.selectByNo("G-1")).thenReturn(cancelled);

        ServiceException ex = assertThrows(ServiceException.class,
                () -> goodsService.receipt(BUYER, "G-1"));

        assertEquals(2002, ex.getCode());
    }

    @Test
    void receiptCompletesGoodsAndPublishesEvent() {
        GoodsOrderDO paid = GoodsOrderDO.builder().orderId(ORDER_ID).orderNo("G-2").goodsId(GOODS_ID)
                .buyerId(BUYER).sellerId(SELLER).amount(new BigDecimal("120.00"))
                .status(GoodsOrderStatusEnum.PAID.getStatus()).build();
        when(goodsOrderMapper.selectByNo("G-2")).thenReturn(paid);
        when(goodsOrderMapper.complete(ORDER_ID)).thenReturn(1);
        when(goodsItemMapper.markSold(GOODS_ID)).thenReturn(1);

        assertEquals(GoodsOrderStatusEnum.COMPLETED.getStatus(), goodsService.receipt(BUYER, "G-2"));
        verify(eventPublisher).publishEvent(any(GoodsSoldEvent.class));
    }

    @Test
    void payRejectedWhenOrderAlreadyClosed() {
        // 超时关闭后再支付必须被拒（5004 已超时），否则会出现"钱扣了但货放回在售"
        GoodsOrderDO timeout = GoodsOrderDO.builder().orderId(ORDER_ID).orderNo("G-3").goodsId(GOODS_ID)
                .buyerId(BUYER).sellerId(SELLER).amount(new BigDecimal("120.00"))
                .status(GoodsOrderStatusEnum.TIMEOUT.getStatus()).build();
        when(goodsOrderMapper.selectByNo("G-3")).thenReturn(timeout);

        ServiceException ex = assertThrows(ServiceException.class,
                () -> goodsService.payOrder(BUYER, "G-3", "P-1"));

        assertEquals(5004, ex.getCode());
    }

    @Test
    void payRejectedWhenOrderAlreadyPaid() {
        // 重复支付要挡住：已支付订单再付一次必须 5005，不能重复扣款
        GoodsOrderDO paid = GoodsOrderDO.builder().orderId(ORDER_ID).orderNo("G-4").goodsId(GOODS_ID)
                .buyerId(BUYER).sellerId(SELLER).amount(new BigDecimal("120.00"))
                .status(GoodsOrderStatusEnum.PAID.getStatus()).build();
        when(goodsOrderMapper.selectByNo("G-4")).thenReturn(paid);

        ServiceException ex = assertThrows(ServiceException.class,
                () -> goodsService.payOrder(BUYER, "G-4", "P-2"));

        assertEquals(5005, ex.getCode());
    }

    @Test
    void statusMachineRejectsIllegalTransition() {
        // 已下架不能直接变已完成；已取消订单不能变已完成
        assertEquals(false, GoodsStatusEnum.canTransition(GoodsStatusEnum.OFF.getStatus(),
                GoodsStatusEnum.SOLD.getStatus()));
        assertEquals(true, GoodsStatusEnum.canTransition(GoodsStatusEnum.ON_SALE.getStatus(),
                GoodsStatusEnum.LOCKED.getStatus()));
        assertEquals(false, GoodsOrderStatusEnum.canTransition(GoodsOrderStatusEnum.CANCELLED.getStatus(),
                GoodsOrderStatusEnum.COMPLETED.getStatus()));
        // 待支付可以取消/超时，但不能跳过支付直接完成
        assertEquals(true, GoodsOrderStatusEnum.canTransition(GoodsOrderStatusEnum.WAIT_PAY.getStatus(),
                GoodsOrderStatusEnum.CANCELLED.getStatus()));
        assertEquals(false, GoodsOrderStatusEnum.canTransition(GoodsOrderStatusEnum.WAIT_PAY.getStatus(),
                GoodsOrderStatusEnum.COMPLETED.getStatus()));
    }
}
