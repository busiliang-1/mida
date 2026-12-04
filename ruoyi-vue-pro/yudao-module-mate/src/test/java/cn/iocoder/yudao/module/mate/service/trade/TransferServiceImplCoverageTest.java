package cn.iocoder.yudao.module.mate.service.trade;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.mate.framework.web.CursorPage;
import cn.iocoder.yudao.module.mate.dal.dataobject.trade.WalletFlowDO;
import cn.iocoder.yudao.module.mate.dal.dataobject.trade.WalletTransferDO;
import cn.iocoder.yudao.module.mate.dal.mysql.trade.WalletFlowMapper;
import cn.iocoder.yudao.module.mate.dal.mysql.trade.WalletTransferMapper;
import cn.iocoder.yudao.module.mate.enums.trade.TransferStatusEnum;
import cn.iocoder.yudao.module.mate.service.auth.AuthService;
import cn.iocoder.yudao.module.mate.service.risk.RiskService;
import cn.iocoder.yudao.module.mate.service.risk.SensitiveWordService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * TransferServiceImpl 的补充覆盖：查询 / 收款 / 撤销 / 定时任务 / 异常分支。
 *
 * <p>{@link TransferAdmissionContractTest} 覆盖准入判定（TC-01~10），
 * 本类覆盖其余分支，两者合起来把该类行覆盖率拉到 80% 以上。
 *
 * <p>重点守住两条：
 * <ul>
 *   <li>查询/收款/撤销都要校验归属（1004），不能只看单号</li>
 *   <li>定时任务单笔失败不能中断整批（catch 后继续）</li>
 * </ul>
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("M4 转账：查询/收款/撤销/定时任务")
class TransferServiceImplCoverageTest {

    private static final Long PAYER = 1007L;
    private static final Long PAYEE = 1008L;
    private static final Long OTHER = 1009L;
    private static final String NO = "T-COVER-001";

    @Mock
    private WalletTransferMapper transferMapper;
    @Mock
    private WalletFlowMapper flowMapper;
    @Mock
    private WalletService walletService;
    @Mock
    private RiskService riskService;
    @Mock
    private AuthService authService;
    @Mock
    private SensitiveWordService sensitiveWordService;

    @InjectMocks
    private TransferServiceImpl transferService;

    private WalletTransferDO transfer(int status) {
        return WalletTransferDO.builder()
                .transferId(1L).transferNo(NO)
                .payerId(PAYER).payeeId(PAYEE)
                .amount(new BigDecimal("100.00")).scene(1)
                .status(status).riskLevel(0)
                .build();
    }

    // ================= 创建：敏感词 / 并发 =================

    @Nested
    @DisplayName("创建时的异常分支")
    class CreateBranches {

        @Test
        @DisplayName("备注命中敏感词 → 4001，且不扣款")
        void remarkHitsSensitiveWord() {
            when(authService.getAuthLevel(PAYER)).thenReturn(2);
            when(transferMapper.selectByNo(anyString())).thenReturn(null);
            when(transferMapper.sumTodayOutgoing(eq(PAYER), any())).thenReturn(BigDecimal.ZERO);
            when(riskService.evaluate(anyLong(), anyInt(), any()))
                    .thenReturn(new RiskService.RiskResult(0, 0));
            when(sensitiveWordService.match(anyString()))
                    .thenReturn(new SensitiveWordService.AuditResult(
                            SensitiveWordService.AuditResult.HIT, List.of("敏感词"), 1));

            TransferService.CreateCmd cmd = new TransferService.CreateCmd(
                    PAYEE, null, new BigDecimal("100.00"), 1, "含敏感词备注");

            ServiceException ex = assertThrows(ServiceException.class,
                    () -> transferService.create(PAYER, cmd, "sw-key"));
            assertEquals(4001, ex.getCode());
            verify(walletService, never()).debit(anyLong(), any());
        }

        @Test
        @DisplayName("并发同 Key 撞唯一键 → 返回先落库的那笔")
        void concurrentSameKey() {
            WalletTransferDO existing = transfer(TransferStatusEnum.SETTLED.getStatus());
            when(authService.getAuthLevel(PAYER)).thenReturn(2);
            // 第一次查没有，插入时撞键，再查有了
            when(transferMapper.selectByNo(anyString()))
                    .thenReturn(null)
                    .thenReturn(existing);
            when(transferMapper.sumTodayOutgoing(eq(PAYER), any())).thenReturn(BigDecimal.ZERO);
            when(riskService.evaluate(anyLong(), anyInt(), any()))
                    .thenReturn(new RiskService.RiskResult(0, 0));
            lenient().when(sensitiveWordService.match(any())).thenReturn(
                    new SensitiveWordService.AuditResult(SensitiveWordService.AuditResult.PASS, List.of(), 1));
            when(transferMapper.insert(any(WalletTransferDO.class)))
                    .thenThrow(new DuplicateKeyException("uk_transfer_no"));

            TransferService.CreateCmd cmd = new TransferService.CreateCmd(
                    PAYEE, null, new BigDecimal("100.00"), 1, null);

            TransferService.CreateResult r = transferService.create(PAYER, cmd, "dup-key");
            assertEquals(NO, r.transferNo(), "撞键时应返回已存在的单号");
        }
    }

    // ================= 列表分页 =================

    @Nested
    @DisplayName("转账列表（游标分页）")
    class ListQuery {

        @Test
        @DisplayName("有下一页 → hasMore=true 且 nextCursor 不为空")
        void hasNextPage() {
            List<WalletTransferDO> rows = new ArrayList<>();
            for (int i = 0; i < 3; i++) {
                rows.add(transfer(TransferStatusEnum.SETTLED.getStatus()));
            }
            when(transferMapper.selectMyTransfers(eq(PAYER), any(), any(), anyInt())).thenReturn(rows);

            CursorPage<TransferService.TransferItem> page = transferService.list(PAYER, null, null, 2);

            assertEquals(2, page.list().size(), "size=2 应只返回 2 条");
            assertTrue(page.hasMore());
            assertNotNull(page.nextCursor());
        }

        @Test
        @DisplayName("无下一页 → hasMore=false")
        void noNextPage() {
            when(transferMapper.selectMyTransfers(eq(PAYER), any(), any(), anyInt()))
                    .thenReturn(List.of(transfer(TransferStatusEnum.SETTLED.getStatus())));

            CursorPage<TransferService.TransferItem> page = transferService.list(PAYER, null, null, 10);

            assertEquals(1, page.list().size());
            assertFalse(page.hasMore());
            assertNull(page.nextCursor());
        }

        @Test
        @DisplayName("游标非数字 → 1001（代码严格校验，不是静默按首页处理）")
        void invalidCursor() {
            // 实测行为：parseCursor 对非数字游标抛 PARAM_INVALID
            ServiceException ex = assertThrows(ServiceException.class,
                    () -> transferService.list(PAYER, null, "not-a-number", 10));
            assertEquals(1001, ex.getCode(), "非法游标应报 1001，而不是静默降级");
        }

        @Test
        @DisplayName("游标为空 → 首页（不传 beforeId）")
        void blankCursor() {
            when(transferMapper.selectMyTransfers(eq(PAYER), any(), isNull(), anyInt()))
                    .thenReturn(List.of());

            CursorPage<TransferService.TransferItem> page =
                    transferService.list(PAYER, null, "  ", 10);

            assertTrue(page.list().isEmpty());
            verify(transferMapper).selectMyTransfers(eq(PAYER), any(), isNull(), anyInt());
        }

        @Test
        @DisplayName("size 超上限 → 被钳到 50")
        void sizeClamped() {
            when(transferMapper.selectMyTransfers(eq(PAYER), any(), any(), eq(51)))
                    .thenReturn(List.of());

            transferService.list(PAYER, null, null, 9999);
            // 内部会 pageSize+1 = 51
            verify(transferMapper).selectMyTransfers(eq(PAYER), any(), any(), eq(51));
        }
    }

    // ================= 详情 =================

    @Nested
    @DisplayName("转账详情")
    class Detail {

        @Test
        @DisplayName("不存在 → 1004（不泄露存在性）")
        void notFound() {
            when(transferMapper.selectByNo(NO)).thenReturn(null);

            ServiceException ex = assertThrows(ServiceException.class,
                    () -> transferService.get(PAYER, NO));
            assertEquals(1004, ex.getCode(), "不存在与无权访问返回同一个码，防枚举");
        }

        @Test
        @DisplayName("既非付款方也非收款方 → 1004")
        void notOwner() {
            when(transferMapper.selectByNo(NO)).thenReturn(transfer(TransferStatusEnum.SETTLED.getStatus()));

            ServiceException ex = assertThrows(ServiceException.class,
                    () -> transferService.get(OTHER, NO));
            assertEquals(1004, ex.getCode());
        }

        @Test
        @DisplayName("付款方查看 → outgoing=true")
        void payerView() {
            when(transferMapper.selectByNo(NO)).thenReturn(transfer(TransferStatusEnum.SETTLED.getStatus()));

            TransferService.TransferDetail d = transferService.get(PAYER, NO);

            assertTrue(d.outgoing());
        }

        @Test
        @DisplayName("收款方查看 → outgoing=false")
        void payeeView() {
            when(transferMapper.selectByNo(NO)).thenReturn(transfer(TransferStatusEnum.SETTLED.getStatus()));

            TransferService.TransferDetail d = transferService.get(PAYEE, NO);

            assertFalse(d.outgoing());
        }
    }

    // ================= 收款确认 =================

    @Nested
    @DisplayName("收款确认")
    class Receipt {

        @Test
        @DisplayName("非收款人 → 1004")
        void notPayee() {
            when(transferMapper.selectByNo(NO)).thenReturn(transfer(TransferStatusEnum.PENDING_SETTLE.getStatus()));

            ServiceException ex = assertThrows(ServiceException.class,
                    () -> transferService.receipt(PAYER, NO));
            assertEquals(1004, ex.getCode());
        }

        @Test
        @DisplayName("已到账 → 幂等返回 2，不重复入账")
        void alreadySettled() {
            when(transferMapper.selectByNo(NO)).thenReturn(transfer(TransferStatusEnum.SETTLED.getStatus()));

            Integer status = transferService.receipt(PAYEE, NO);

            assertEquals(TransferStatusEnum.SETTLED.getStatus(), status);
            verify(walletService, never()).credit(anyLong(), any());
        }

        @Test
        @DisplayName("待支付状态 → 2002（状态不允许收款）")
        void wrongStatus() {
            when(transferMapper.selectByNo(NO)).thenReturn(transfer(TransferStatusEnum.WAITING_PAY.getStatus()));

            ServiceException ex = assertThrows(ServiceException.class,
                    () -> transferService.receipt(PAYEE, NO));
            assertEquals(2002, ex.getCode());
        }

        @Test
        @DisplayName("待到账 → 入账并置为已到账")
        void settleFromPending() {
            WalletTransferDO t = transfer(TransferStatusEnum.PENDING_SETTLE.getStatus());
            when(transferMapper.selectByNo(NO)).thenReturn(t);
            // receipt 内部走 settle()，第一件事是 CAS 改状态
            when(transferMapper.markSettled(1L)).thenReturn(1);
            when(walletService.credit(eq(PAYEE), any())).thenReturn(new BigDecimal("200.00"));

            Integer status = transferService.receipt(PAYEE, NO);

            assertEquals(TransferStatusEnum.SETTLED.getStatus(), status);
            verify(walletService).credit(eq(PAYEE), eq(new BigDecimal("100.00")));
            verify(flowMapper).insert(any(WalletFlowDO.class));
        }
    }

    // ================= 撤销 =================

    @Nested
    @DisplayName("撤销转账")
    class Cancel {

        @Test
        @DisplayName("非付款人 → 1004")
        void notPayer() {
            when(transferMapper.selectByNo(NO)).thenReturn(transfer(TransferStatusEnum.PENDING_SETTLE.getStatus()));

            ServiceException ex = assertThrows(ServiceException.class,
                    () -> transferService.cancel(OTHER, NO));
            assertEquals(1004, ex.getCode());
        }

        @Test
        @DisplayName("已撤销 → 幂等返回 3")
        void alreadyCancelled() {
            when(transferMapper.selectByNo(NO)).thenReturn(transfer(TransferStatusEnum.CANCELLED.getStatus()));

            Integer status = transferService.cancel(PAYER, NO);

            assertEquals(TransferStatusEnum.CANCELLED.getStatus(), status);
        }

        @Test
        @DisplayName("已到账 → 2002（不能再撤销）")
        void settledCannotCancel() {
            when(transferMapper.selectByNo(NO)).thenReturn(transfer(TransferStatusEnum.SETTLED.getStatus()));

            ServiceException ex = assertThrows(ServiceException.class,
                    () -> transferService.cancel(PAYER, NO));
            assertEquals(2002, ex.getCode());
        }

        @Test
        @DisplayName("并发：markCancelled 返回 0（已被定时任务入账）→ 2002")
        void raceWithJob() {
            when(transferMapper.selectByNo(NO)).thenReturn(transfer(TransferStatusEnum.PENDING_SETTLE.getStatus()));
            when(transferMapper.markCancelled(anyLong())).thenReturn(0);
            // 回查时发现已到账
            when(transferMapper.selectByNo(NO))
                    .thenReturn(transfer(TransferStatusEnum.PENDING_SETTLE.getStatus()))
                    .thenReturn(transfer(TransferStatusEnum.SETTLED.getStatus()));

            ServiceException ex = assertThrows(ServiceException.class,
                    () -> transferService.cancel(PAYER, NO));
            assertEquals(2002, ex.getCode());
        }

        @Test
        @DisplayName("撤销成功 → 退款给付款方")
        void cancelRefunds() {
            when(transferMapper.selectByNo(NO)).thenReturn(transfer(TransferStatusEnum.PENDING_SETTLE.getStatus()));
            when(transferMapper.markCancelled(anyLong())).thenReturn(1);
            when(walletService.credit(eq(PAYER), any())).thenReturn(new BigDecimal("500.00"));

            Integer status = transferService.cancel(PAYER, NO);

            assertEquals(TransferStatusEnum.CANCELLED.getStatus(), status);
            verify(walletService).credit(eq(PAYER), eq(new BigDecimal("100.00")));
        }
    }

    // ================= 定时任务 =================

    @Nested
    @DisplayName("延迟到账定时任务")
    class DelayJob {

        @Test
        @DisplayName("到期单笔 → 入账")
        void settleOne() {
            WalletTransferDO t = transfer(TransferStatusEnum.PENDING_SETTLE.getStatus());
            when(transferMapper.selectById(1L)).thenReturn(t);
            when(transferMapper.markSettled(1L)).thenReturn(1);
            when(walletService.credit(eq(PAYEE), any())).thenReturn(new BigDecimal("200.00"));

            assertTrue(transferService.settleOne(1L));
            verify(walletService).credit(eq(PAYEE), eq(new BigDecimal("100.00")));
        }

        @Test
        @DisplayName("单据不存在 → false")
        void settleOneNotFound() {
            when(transferMapper.selectById(anyLong())).thenReturn(null);

            assertFalse(transferService.settleOne(999L));
            verify(walletService, never()).credit(anyLong(), any());
        }

        @Test
        @DisplayName("状态不对（已到账）→ false，不重复入账")
        void settleOneWrongStatus() {
            when(transferMapper.selectById(1L)).thenReturn(transfer(TransferStatusEnum.SETTLED.getStatus()));

            assertFalse(transferService.settleOne(1L));
            verify(walletService, never()).credit(anyLong(), any());
        }

        @Test
        @DisplayName("CAS 失败但已被别人置为已到账 → 返回 true（视为已入账）")
        void settleOneCasConflictButSettled() {
            when(transferMapper.selectById(1L)).thenReturn(transfer(TransferStatusEnum.PENDING_SETTLE.getStatus()));
            when(transferMapper.markSettled(1L)).thenReturn(0);
            // 回查发现已是已到账
            when(transferMapper.selectById(1L))
                    .thenReturn(transfer(TransferStatusEnum.PENDING_SETTLE.getStatus()))
                    .thenReturn(transfer(TransferStatusEnum.SETTLED.getStatus()));

            assertTrue(transferService.settleOne(1L));
            verify(walletService, never()).credit(anyLong(), any());
        }

        @Test
        @DisplayName("settleDue 单笔抛异常不中断整批")
        void settleDueSingleFailureDoesNotAbort() {
            WalletTransferDO bad = transfer(TransferStatusEnum.PENDING_SETTLE.getStatus());
            bad.setTransferId(1L);
            WalletTransferDO good = transfer(TransferStatusEnum.PENDING_SETTLE.getStatus());
            good.setTransferId(2L);

            when(transferMapper.selectDue(any(), anyInt())).thenReturn(List.of(bad, good));
            when(transferMapper.selectById(1L)).thenReturn(bad);
            when(transferMapper.selectById(2L)).thenReturn(good);
            when(transferMapper.markSettled(1L)).thenThrow(new RuntimeException("DB error"));
            when(transferMapper.markSettled(2L)).thenReturn(1);
            when(walletService.credit(eq(PAYEE), any())).thenReturn(new BigDecimal("300.00"));

            int settled = transferService.settleDue();

            assertEquals(1, settled, "第一笔失败不影响第二笔，应成功入账 1 笔");
        }
    }
}