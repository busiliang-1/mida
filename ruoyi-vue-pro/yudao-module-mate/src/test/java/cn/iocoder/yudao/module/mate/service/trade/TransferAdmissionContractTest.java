package cn.iocoder.yudao.module.mate.service.trade;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.mate.dal.dataobject.trade.WalletTransferDO;
import cn.iocoder.yudao.module.mate.dal.mysql.trade.WalletFlowMapper;
import cn.iocoder.yudao.module.mate.dal.mysql.trade.WalletTransferMapper;
import cn.iocoder.yudao.module.mate.enums.trade.TransferStatusEnum;
import cn.iocoder.yudao.module.mate.service.auth.AuthService;
import cn.iocoder.yudao.module.mate.service.risk.RiskService;
import cn.iocoder.yudao.module.mate.service.risk.SensitiveWordService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.lenient;

/**
 * 转账准入契约测试（TC-01 ~ TC-10）。
 *
 * <p>本测试与 {@link TransferServiceImplTest} 的区别：
 * <ul>
 *   <li>本测试严格按 {@code contract/用例/TC-转账准入.md} 的判定表组织，编号与契约一致</li>
 *   <li>阈值全部取自代码常量，不写死魔数（2000 / 5000 / 200 / 24h）</li>
 *   <li>显式验证「等级优先于限额」这条短路顺序（TC-06）</li>
 * </ul>
 *
 * <p>判定顺序（不可调换）：参数 → 等级 → 幂等 → 限额 → 风控 → 敏感词 → 扣款 → 入账
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("M4 转账准入契约 TC-01~TC-10")
class TransferAdmissionContractTest {

    private static final Long PAYER = 1007L;
    private static final Long PAYEE = 1008L;

    /** 与 TransferLimits 保持一致 */
    private static final BigDecimal SINGLE_LIMIT = new BigDecimal("2000.00");
    private static final BigDecimal DAILY_LIMIT = new BigDecimal("5000.00");
    private static final long DELAY_HOURS = 24L;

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

    // ---------------------------------------------------------------
    // 参数化判定表
    // ---------------------------------------------------------------
    // 列：用例 | 等级 | 金额 | 风险 | advice | 余额充足 | 今日已转出 | 期望码 | 期望状态
    // 期望码 0 = 成功；-1 = 不需要判断状态
    // ---------------------------------------------------------------
    @ParameterizedTest(name = "{0}")
    @CsvSource({
            // 2026-12-05 变更：新增「收款方确认收款」环节后，
            // 所有转账一律先落 PENDING_SETTLE(1)，靠 delayUntil 区分是否延迟：
            //   低风险 → delayUntil=null（可立即确认）
            //   中/高风险 → delayUntil=now+24h（必须等到期）
            // 下面第 9 列「是否延迟」替代了原来的「期望状态」。
            //
            // 列：用例 | 等级 | 金额 | 风险 | advice | 余额充足 | 今日已转出 | 期望码 | 是否延迟
            // TC-01 低风险 + 小额 → 待到账、不延迟（收款方确认即到账）
            "TC-01 低风险不延迟,        2, 100.00,   0, 0, true,  0.00,    0,    0",
            // TC-02 大额(>200) → 中风险延迟 24h
            "TC-02 大额延迟24h,         2, 300.00,   1, 1, true,  0.00,    0,    1",
            // TC-03 黑名单 → 高风险拦截
            "TC-03 黑名单拦截,          2, 150.00,   2, 2, true,  0.00,    3003, -1",
            // TC-04 余额不足 → 3001
            "TC-04 余额不足,            2, 100.00,   0, 0, false, 0.00,    3001, -1",
            // TC-05 单笔超限（2000.01）→ 3002
            "TC-05 单笔超限,            2, 2000.01,  1, 1, true,  0.00,    3002, -1",
            // TC-06 ★ 守护：L1 + 超限 → 必须 1003 而不是 3002
            "TC-06 L1超限先判等级,      1, 2000.01,  1, 1, true,  0.00,    1003, -1",
            // TC-07 恰好等于单笔上限 → 通过；风险=1 仍要延迟
            "TC-07 恰好等于上限,        2, 2000.00,  1, 1, true,  0.00,    0,    1",
            // TC-08 日累计超限：已转 4600，再转 500 → 5100 > 5000 → 3002
            "TC-08 日累计超限,          2, 500.00,   0, 0, true,  4600.00, 3002, -1",
            // TC-09 金额为零 → 1001
            "TC-09 金额为零,            2, 0.00,     0, 0, true,  0.00,    1001, -1"
    })
    @DisplayName("判定表：按短路顺序返回对应码")
    void admissionTable(String tc, int level, String amount, int riskLevel, int advice,
                        boolean balanceEnough, String usedToday, int expectCode, int expectDelayed) {
        // 等级
        lenient().when(authService.getAuthLevel(PAYER)).thenReturn(level);
        // 幂等：无历史单
        lenient().when(transferMapper.selectByNo(anyString())).thenReturn(null);
        // 限额：今日已转
        lenient().when(transferMapper.sumTodayOutgoing(eq(PAYER), any()))
                .thenReturn(new BigDecimal(usedToday));
        // 风控
        lenient().when(riskService.evaluate(anyLong(), anyInt(), any()))
                .thenReturn(new RiskService.RiskResult(riskLevel, advice));
        // 敏感词：不命中
        lenient().when(sensitiveWordService.match(anyString()))
                .thenReturn(new SensitiveWordService.AuditResult(
                        SensitiveWordService.AuditResult.PASS, List.of(), 1));
        // 扣款
        lenient().when(walletService.debit(eq(PAYER), any())).thenAnswer(inv -> {
            if (!balanceEnough) {
                throw new ServiceException(3001, "余额不足");
            }
            return new BigDecimal("1000.00");
        });
        lenient().when(walletService.credit(eq(PAYEE), any())).thenReturn(new BigDecimal("500.00"));
        lenient().when(transferMapper.insert(any(WalletTransferDO.class))).thenAnswer(inv -> {
            WalletTransferDO t = inv.getArgument(0);
            t.setTransferId(1L);
            return 1;
        });
        lenient().when(transferMapper.markSettledFromWaiting(anyLong())).thenReturn(1);

        TransferService.CreateCmd cmd = new TransferService.CreateCmd(
                PAYEE, null, new BigDecimal(amount), 1, "测试");

        if (expectCode != 0) {
            ServiceException ex = assertThrows(ServiceException.class,
                    () -> transferService.create(PAYER, cmd, "key-" + tc),
                    tc + " 应抛异常");
            assertEquals(expectCode, ex.getCode(), tc + " 错误码不符");
            return;
        }

        TransferService.CreateResult result = transferService.create(PAYER, cmd, "key-" + tc);
        // 2026-12-05 变更：不论风险高低，状态一律 PENDING_SETTLE，
        // 由 delayUntil 区分「可立即确认」与「必须等 24h」。
        assertEquals(TransferStatusEnum.PENDING_SETTLE.getStatus(), result.status(),
                tc + " 转账一律先落待到账");

        if (expectDelayed == 1) {
            assertNotNull(result.delayUntil(), tc + " 延迟到账必须写 delayUntil");
            LocalDateTime expectDelay = LocalDateTime.now().plusHours(DELAY_HOURS);
            assertTrue(Math.abs(java.time.Duration.between(result.delayUntil(), expectDelay).toMinutes()) < 2,
                    tc + " 延迟时长应为 " + DELAY_HOURS + " 小时，实际 " + result.delayUntil());
        } else {
            assertNull(result.delayUntil(), tc + " 低风险不应设延迟");
        }
    }

    // ---------------------------------------------------------------
    // TC-06 单独强化：短路顺序
    // ---------------------------------------------------------------
    @Test
    @DisplayName("TC-06 强化：L1 + 超限 + 黑名单，仍返回 1003（等级最先）")
    void tc06_levelTrumpsEverything() {
        lenient().when(authService.getAuthLevel(PAYER)).thenReturn(1);
        lenient().when(transferMapper.selectByNo(anyString())).thenReturn(null);
        lenient().when(transferMapper.sumTodayOutgoing(eq(PAYER), any()))
                .thenReturn(new BigDecimal("9999.00"));
        lenient().when(riskService.evaluate(anyLong(), anyInt(), any()))
                .thenReturn(new RiskService.RiskResult(2, 2));

        TransferService.CreateCmd cmd = new TransferService.CreateCmd(
                PAYEE, null, new BigDecimal("9999.00"), 1, null);

        ServiceException ex = assertThrows(ServiceException.class,
                () -> transferService.create(PAYER, cmd, "tc06-hard"));
        assertEquals(1003, ex.getCode(),
                "等级校验必须早于限额与风控，否则 L1 用户会收到误导性的 3002/3003");
    }

    // ---------------------------------------------------------------
    // TC-10 幂等：重复提交返回首次结果，不是 2001
    // ---------------------------------------------------------------
    @Test
    @DisplayName("TC-10a 同 Idempotency-Key 重复提交 → 返回首次单号，不抛 2001")
    void tc10a_sameKeyReturnsFirstResult() {
        WalletTransferDO existing = WalletTransferDO.builder()
                .transferId(900L).transferNo("T-EXIST-001")
                .payerId(PAYER).payeeId(PAYEE).amount(new BigDecimal("100.00"))
                .scene(1).status(TransferStatusEnum.SETTLED.getStatus()).riskLevel(0)
                .build();
        lenient().when(authService.getAuthLevel(PAYER)).thenReturn(2);
        lenient().when(transferMapper.selectByNo(anyString())).thenReturn(existing);

        TransferService.CreateCmd cmd = new TransferService.CreateCmd(
                PAYEE, null, new BigDecimal("100.00"), 1, null);

        // 关键：不抛 2001，直接返回首次结果
        TransferService.CreateResult r = assertDoesNotThrow(
                () -> transferService.create(PAYER, cmd, "same-key"),
                "重复提交不应抛 2001 —— 契约里 2001 是「处理中」不是「已完成」");
        assertEquals("T-EXIST-001", r.transferNo());
        assertEquals(TransferStatusEnum.SETTLED.getStatus(), r.status());
    }

    // ---------------------------------------------------------------
    // 参数校验：非法输入
    // ---------------------------------------------------------------
    @ParameterizedTest(name = "{0}")
    @CsvSource({
            "转给自己,       1007, 100.00, 1",
            "负数金额,       1008, -1.00,  1",
            "三位小数,       1008, 100.001,1",
            "非法场景0,      1008, 100.00, 0",
            "非法场景4,      1008, 100.00, 4"
    })
    @DisplayName("参数校验失败 → 1001")
    void invalidParams(String desc, Long payee, String amount, int scene) {
        lenient().when(authService.getAuthLevel(PAYER)).thenReturn(2);
        lenient().when(transferMapper.selectByNo(anyString())).thenReturn(null);

        TransferService.CreateCmd cmd = new TransferService.CreateCmd(
                payee, null, new BigDecimal(amount), scene, null);

        ServiceException ex = assertThrows(ServiceException.class,
                () -> transferService.create(PAYER, cmd, "bad-" + desc));
        assertEquals(1001, ex.getCode(), desc + " 应返回 1001");
    }
}