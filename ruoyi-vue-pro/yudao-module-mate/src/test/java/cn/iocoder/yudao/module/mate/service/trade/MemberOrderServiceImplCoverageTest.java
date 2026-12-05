package cn.iocoder.yudao.module.mate.service.trade;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.mate.dal.dataobject.trade.MemberOrderDO;
import cn.iocoder.yudao.module.mate.dal.dataobject.trade.TradePayNotifyDO;
import cn.iocoder.yudao.module.mate.dal.mysql.trade.MemberOrderMapper;
import cn.iocoder.yudao.module.mate.dal.mysql.trade.TradePayNotifyMapper;
import cn.iocoder.yudao.module.mate.event.MemberOrderPaidEvent;
import cn.iocoder.yudao.module.mate.framework.trade.MockPayChannel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DuplicateKeyException;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * MemberOrderServiceImpl 补充覆盖：套餐列表 / 下单 / 支付回调 / 订单查询。
 *
 * <p><b>资金核心，重点守住</b>：
 * <ul>
 *   <li>回调幂等：同 event_id 重复 → 只处理一次，权益只发一组（J3 核心断言）</li>
 *   <li>金额不符 → 5001（防伪造回调）</li>
 *   <li>已生效订单再次回调 → 幂等返回，不重复发权益</li>
 *   <li>订单生效与权益发放同事务（一个 @Transactional）</li>
 * </ul>
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("M4 会员订单：下单/回调/查询")
class MemberOrderServiceImplCoverageTest {

    private static final Long USER = 1007L;
    private static final String ORDER_NO = "M-COVER-001";

    @Mock
    private MemberOrderMapper memberOrderMapper;
    @Mock
    private TradePayNotifyMapper payNotifyMapper;
    @Mock
    private MemberBenefitService memberBenefitService;
    @Mock
    private MockPayChannel payChannel;
    @Mock
    private ApplicationEventPublisher eventPublisher;
    /** lily 12-04 重构：套餐改为从 MemberPlanService 读取，不再用 MemberPackageEnum */
    @Mock
    private MemberPlanService memberPlanService;

    @InjectMocks
    private MemberOrderServiceImpl memberOrderService;

    /** 构造一个基础套餐：1 个月 · 9.90 元 */
    private MemberPlanService.Plan plan(int packageId) {
        return new MemberPlanService.Plan(packageId, "monthly", "基础会员", 30, 1,
                new BigDecimal("9.90"), null, "");
    }

    private MemberOrderDO order(int status, String amount) {
        return MemberOrderDO.builder()
                .orderId(6201L).orderNo(ORDER_NO).userId(USER)
                .orderType(1).packageId(1).durationMonth(1)
                .amount(new BigDecimal(amount)).status(status)
                .build();
    }

    private MemberOrderService.CallbackCmd cmd(String status) {
        return new MemberOrderService.CallbackCmd(
                "EVT-001", ORDER_NO, "TRADE-001", new BigDecimal("9.90"), status, LocalDateTime.now());
    }

    // ================= 套餐列表 =================

    @Test
    @DisplayName("listPackages 返回套餐列表（来自 MemberPlanService）")
    void listPackages() {
        when(memberPlanService.listPlans())
                .thenReturn(List.of(plan(1), plan(2), plan(3)));

        List<MemberOrderService.PackageItem> list = memberOrderService.listPackages();

        assertEquals(3, list.size());
        assertTrue(list.stream().anyMatch(p -> p.packageId() == 1));
    }

    // ================= 下单 =================

    @Nested
    @DisplayName("创建会员订单")
    class CreateMemberOrder {

        @Test
        @DisplayName("套餐不存在 → 1001")
        void invalidPackage() {
            when(memberPlanService.get(999)).thenReturn(null);
            ServiceException ex = assertThrows(ServiceException.class,
                    () -> memberOrderService.createMemberOrder(USER, 999, 1, "k1"));
            assertEquals(1001, ex.getCode());
        }

        @Test
        @DisplayName("缺幂等键 → 1001")
        void blankKey() {
            when(memberPlanService.get(1)).thenReturn(plan(1));
            ServiceException ex = assertThrows(ServiceException.class,
                    () -> memberOrderService.createMemberOrder(USER, 1, 1, "  "));
            assertEquals(1001, ex.getCode());
        }

        @Test
        @DisplayName("时长 <=0 或 >36 → 1001")
        void invalidMonths() {
            when(memberPlanService.get(1)).thenReturn(plan(1));
            assertThrows(ServiceException.class,
                    () -> memberOrderService.createMemberOrder(USER, 1, 0, "k1"));
            assertThrows(ServiceException.class,
                    () -> memberOrderService.createMemberOrder(USER, 1, 37, "k1"));
        }

        @Test
        @DisplayName("正常下单 → 状态 0 待支付，金额按时长比例")
        void success() {
            when(memberPlanService.get(1)).thenReturn(plan(1));
            when(memberOrderMapper.selectByNo(anyString())).thenReturn(null);
            when(memberOrderMapper.insert(any(MemberOrderDO.class))).thenReturn(1);
            when(payChannel.checkoutUrl(anyString(), any())).thenReturn("https://mock-pay.local/cashier");

            MemberOrderService.CreateOrderResult r =
                    memberOrderService.createMemberOrder(USER, 1, 3, "k1");

            assertNotNull(r.orderNo());
            assertEquals(0, r.status());
            // 基础会员 1 个月 9.90，买 3 个月 = 29.70
            assertEquals(0, new BigDecimal("29.70").compareTo(r.amount()));
        }

        @Test
        @DisplayName("重复幂等键 → 返回已有订单")
        void idempotent() {
            when(memberPlanService.get(1)).thenReturn(plan(1));
            when(memberOrderMapper.selectByNo(anyString())).thenReturn(order(0, "9.90"));
            when(payChannel.checkoutUrl(anyString(), any())).thenReturn("url");

            MemberOrderService.CreateOrderResult r =
                    memberOrderService.createMemberOrder(USER, 1, 1, "same-key");

            assertEquals(ORDER_NO, r.orderNo());
            verify(memberOrderMapper, never()).insert(any(MemberOrderDO.class));
        }

        @Test
        @DisplayName("并发撞唯一键 → 回查返回")
        void concurrent() {
            when(memberPlanService.get(1)).thenReturn(plan(1));
            when(memberOrderMapper.selectByNo(anyString()))
                    .thenReturn(null)
                    .thenReturn(order(0, "9.90"));
            when(memberOrderMapper.insert(any(MemberOrderDO.class)))
                    .thenThrow(new DuplicateKeyException("uk_order_no"));
            when(payChannel.checkoutUrl(anyString(), any())).thenReturn("url");

            MemberOrderService.CreateOrderResult r =
                    memberOrderService.createMemberOrder(USER, 1, 1, "race");

            assertEquals(ORDER_NO, r.orderNo());
        }
    }

    // ================= 增值服务 =================

    @Test
    @DisplayName("增值订单：type 越界或空 → 1001")
    void valueAddedInvalid() {
        assertThrows(ServiceException.class,
                () -> memberOrderService.createValueAddedOrder(USER, 0, null, "k"));
        assertThrows(ServiceException.class,
                () -> memberOrderService.createValueAddedOrder(USER, 3, null, "k"));
        assertThrows(ServiceException.class,
                () -> memberOrderService.createValueAddedOrder(USER, 1, null, " "));
    }

    @Test
    @DisplayName("增值订单：type=1 置顶券，orderType=2")
    void valueAddedSuccess() {
        when(memberOrderMapper.selectByNo(anyString())).thenReturn(null);
        when(memberOrderMapper.insert(any(MemberOrderDO.class))).thenReturn(1);
        when(payChannel.checkoutUrl(anyString(), any())).thenReturn("url");

        MemberOrderService.CreateOrderResult r =
                memberOrderService.createValueAddedOrder(USER, 1, "goods-1", "k");

        ArgumentCaptor<MemberOrderDO> cap = ArgumentCaptor.forClass(MemberOrderDO.class);
        verify(memberOrderMapper).insert(cap.capture());
        assertEquals(2, cap.getValue().getOrderType().intValue(), "增值服务 orderType 应为 2");
        assertNotNull(r.orderNo());
    }

    // ================= 支付回调（核心） =================

    @Nested
    @DisplayName("支付回调幂等")
    class Callback {

        @Test
        @DisplayName("缺 eventId 或 orderNo → 1001")
        void invalidCmd() {
            ServiceException ex = assertThrows(ServiceException.class,
                    () -> memberOrderService.handleCallback("sig", null, "{}"));
            assertEquals(1001, ex.getCode());
        }

        @Test
        @DisplayName("同 event_id 重复回调 → 直接返回，权益只发一次（J3 核心）")
        void duplicateEventIgnored() {
            when(payNotifyMapper.selectByEventId("EVT-001"))
                    .thenReturn(TradePayNotifyDO.builder().eventId("EVT-001").build());

            memberOrderService.handleCallback("sig", cmd("SUCCESS"), "{}");

            verify(memberBenefitService, never()).issue(anyLong(), anyString(), any(), any());
            verify(memberOrderMapper, never()).markPaid(anyLong(), anyString(), any(), any());
            verify(eventPublisher, never()).publishEvent(any());
        }

        @Test
        @DisplayName("并发撞 event_id → 静默返回，不重复发权益")
        void concurrentDuplicateEvent() {
            when(payNotifyMapper.selectByEventId(anyString())).thenReturn(null);
            when(payNotifyMapper.insert(any(TradePayNotifyDO.class)))
                    .thenThrow(new DuplicateKeyException("uk_event_id"));

            memberOrderService.handleCallback("sig", cmd("SUCCESS"), "{}");

            verify(memberBenefitService, never()).issue(anyLong(), anyString(), any(), any());
        }

        @Test
        @DisplayName("非 SUCCESS 状态 → 只记录，不改订单")
        void nonSuccessStatus() {
            when(payNotifyMapper.selectByEventId(anyString())).thenReturn(null);
            when(payNotifyMapper.insert(any(TradePayNotifyDO.class))).thenReturn(1);

            memberOrderService.handleCallback("sig", cmd("CLOSED"), "{}");

            verify(memberOrderMapper, never()).markPaid(anyLong(), anyString(), any(), any());
            verify(memberBenefitService, never()).issue(anyLong(), anyString(), any(), any());
        }

        @Test
        @DisplayName("订单不存在 → 1004")
        void orderNotFound() {
            when(payNotifyMapper.selectByEventId(anyString())).thenReturn(null);
            when(payNotifyMapper.insert(any(TradePayNotifyDO.class))).thenReturn(1);
            when(memberOrderMapper.selectByNo(anyString())).thenReturn(null);

            ServiceException ex = assertThrows(ServiceException.class,
                    () -> memberOrderService.handleCallback("sig", cmd("SUCCESS"), "{}"));
            assertEquals(1004, ex.getCode());
        }

        @Test
        @DisplayName("金额不符 → 5001（防伪造回调）")
        void amountMismatch() {
            when(payNotifyMapper.selectByEventId(anyString())).thenReturn(null);
            when(payNotifyMapper.insert(any(TradePayNotifyDO.class))).thenReturn(1);
            when(memberOrderMapper.selectByNo(anyString())).thenReturn(order(0, "9.90"));

            MemberOrderService.CallbackCmd bad = new MemberOrderService.CallbackCmd(
                    "EVT-002", ORDER_NO, "T-1", new BigDecimal("0.01"), "SUCCESS", LocalDateTime.now());

            ServiceException ex = assertThrows(ServiceException.class,
                    () -> memberOrderService.handleCallback("sig", bad, "{}"));
            assertEquals(5001, ex.getCode(),
                    "金额不符必须拒，否则回调被改成 0.01 就能白拿会员");
        }

        @Test
        @DisplayName("订单已生效 → 幂等返回，不重复发权益")
        void alreadyActive() {
            when(payNotifyMapper.selectByEventId(anyString())).thenReturn(null);
            when(payNotifyMapper.insert(any(TradePayNotifyDO.class))).thenReturn(1);
            when(memberOrderMapper.selectByNo(anyString())).thenReturn(order(2, "9.90"));

            memberOrderService.handleCallback("sig", cmd("SUCCESS"), "{}");

            verify(memberBenefitService, never()).issue(anyLong(), anyString(), any(), any());
        }

        @Test
        @DisplayName("首次成功回调 → 订单生效 + 发权益 + 发事件")
        void successFirstTime() {
            when(payNotifyMapper.selectByEventId(anyString())).thenReturn(null);
            when(payNotifyMapper.insert(any(TradePayNotifyDO.class))).thenReturn(1);
            when(memberOrderMapper.selectByNo(anyString())).thenReturn(order(0, "9.90"));
            when(memberBenefitService.nextExpireAt(eq(USER), anyInt()))
                    .thenReturn(LocalDateTime.now().plusMonths(1));
            // lily 12-04 改：结算走 CAS 的 markPaid（防止并发重复入账），不再是 updateById
            when(memberOrderMapper.markPaid(anyLong(), anyString(), any(), any())).thenReturn(1);

            memberOrderService.handleCallback("sig", cmd("SUCCESS"), "{}");

            verify(memberOrderMapper).markPaid(eq(6201L), anyString(), any(), any());
            verify(memberBenefitService).issue(eq(USER), eq(ORDER_NO), any(), any());
            verify(eventPublisher).publishEvent(any(MemberOrderPaidEvent.class));
        }

        @Test
        @DisplayName("续费起始 = 原到期时间（不损失天数）")
        void renewStartsFromOriginalExpiry() {
            LocalDateTime originalExpiry = LocalDateTime.now().plusDays(20);
            when(payNotifyMapper.selectByEventId(anyString())).thenReturn(null);
            when(payNotifyMapper.insert(any(TradePayNotifyDO.class))).thenReturn(1);
            when(memberOrderMapper.selectByNo(anyString())).thenReturn(order(0, "9.90"));
            when(memberBenefitService.nextExpireAt(eq(USER), anyInt())).thenReturn(originalExpiry);
            when(memberOrderMapper.markPaid(anyLong(), anyString(), any(), any())).thenReturn(1);

            memberOrderService.handleCallback("sig", cmd("SUCCESS"), "{}");

            // 结算走 markPaid(orderId, payNo, paidAmount, expireAt)，expireAt 是第 4 个参数
            ArgumentCaptor<LocalDateTime> expCap = ArgumentCaptor.forClass(LocalDateTime.class);
            verify(memberOrderMapper).markPaid(anyLong(), anyString(), any(), expCap.capture());
            assertEquals(originalExpiry, expCap.getValue(),
                    "expireAt 必须来自 nextExpireAt（原到期），不是 now()+时长");
        }
    }

    // ================= 订单查询 =================

    @Test
    @DisplayName("查他人订单 → 1004")
    void queryOthersOrder() {
        when(memberOrderMapper.selectByNo(ORDER_NO)).thenReturn(order(2, "9.90"));

        ServiceException ex = assertThrows(ServiceException.class,
                () -> memberOrderService.getOrderStatus(9999L, ORDER_NO));
        assertEquals(1004, ex.getCode());
    }

    @Test
    @DisplayName("订单不存在 → 1004")
    void queryNotFound() {
        when(memberOrderMapper.selectByNo(anyString())).thenReturn(null);

        ServiceException ex = assertThrows(ServiceException.class,
                () -> memberOrderService.getOrderStatus(USER, "NOT-EXIST"));
        assertEquals(1004, ex.getCode());
    }

    @Test
    @DisplayName("查自己订单 → 返回状态")
    void queryOwn() {
        when(memberOrderMapper.selectByNo(ORDER_NO)).thenReturn(order(2, "9.90"));

        assertEquals(2, memberOrderService.getOrderStatus(USER, ORDER_NO));
    }
}