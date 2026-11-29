package cn.iocoder.yudao.module.mate.service.trade;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.mate.dal.dataobject.trade.WalletAccountDO;
import cn.iocoder.yudao.module.mate.dal.mysql.trade.WalletAccountMapper;
import cn.iocoder.yudao.module.mate.dal.mysql.trade.WalletTransferMapper;
import cn.iocoder.yudao.module.mate.framework.trade.TransferLimits;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * M4 钱包测试。
 *
 * <p>覆盖重点（资金核心，规划要求 ≥80%）：
 * <ul>
 *   <li>开户幂等：并发撞唯一键要回查，不能报错</li>
 *   <li>扣款：影响行数为 0 时必须抛 3001，绝不能"先查后扣"</li>
 *   <li>入账：失败也要抛异常，不能静默吞掉</li>
 *   <li>额度余量：不能为负，超额时显示 0</li>
 * </ul>
 *
 * <p><b>设计意图</b>：扣款依赖 SQL 的 {@code available_amount >= ?} 条件，
 * 而不是 Java 里先查后扣 —— 唯一可信的判断在数据库。测试要守住这一点。
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("M4 钱包")
class WalletServiceImplTest {

    private static final Long USER = 1007L;
    private static final Long USER_NEW = 1099L;

    @Mock
    private WalletAccountMapper accountMapper;
    @Mock
    private WalletTransferMapper transferMapper;

    @InjectMocks
    private WalletServiceImpl walletService;

    private WalletAccountDO account(String available) {
        return WalletAccountDO.builder()
                .accountId(2007L).userId(USER)
                .availableAmount(new BigDecimal(available))
                .frozenAmount(BigDecimal.ZERO)
                .version(0)
                .build();
    }

    // ================= 开户 =================

    @Test
    @DisplayName("getOrCreate 已有账户 → 直接返回，不插入")
    void getOrCreate_existing() {
        when(accountMapper.selectByUserId(USER)).thenReturn(account("100.00"));

        WalletAccountDO r = walletService.getOrCreate(USER);

        assertEquals(new BigDecimal("100.00"), r.getAvailableAmount());
        verify(accountMapper, never()).insert(any(WalletAccountDO.class));
    }

    @Test
    @DisplayName("getOrCreate 无账户 → 建零余额账户")
    void getOrCreate_createNew() {
        when(accountMapper.selectByUserId(USER_NEW)).thenReturn(null);

        WalletAccountDO r = walletService.getOrCreate(USER_NEW);

        assertEquals(0, BigDecimal.ZERO.compareTo(r.getAvailableAmount()),
                "新账户可用余额应为 0.00");
        assertEquals(0, BigDecimal.ZERO.compareTo(r.getFrozenAmount()),
                "新账户冻结余额应为 0.00");
        assertEquals(0, r.getVersion());
        verify(accountMapper).insert(any(WalletAccountDO.class));
    }

    @Test
    @DisplayName("getOrCreate 并发撞唯一键 → 回查已有账户，不报错")
    void getOrCreate_duplicateKeyRace() {
        WalletAccountDO existing = account("88.00");
        when(accountMapper.selectByUserId(USER_NEW))
                .thenReturn(null)          // 第一次查：没有
                .thenReturn(existing);     // 撞键后回查：有了
        when(accountMapper.insert(any(WalletAccountDO.class)))
                .thenThrow(new DuplicateKeyException("uk_user_id"));

        WalletAccountDO r = walletService.getOrCreate(USER_NEW);

        assertEquals(new BigDecimal("88.00"), r.getAvailableAmount(),
                "并发开户应回查并返回已存在的账户，而不是抛异常");
    }

    @Test
    @DisplayName("getOrCreate null 用户 → 1001")
    void getOrCreate_nullUser() {
        ServiceException ex = assertThrows(ServiceException.class,
                () -> walletService.getOrCreate(null));
        assertEquals(1001, ex.getCode());
    }

    // ================= 扣款 =================

    @Test
    @DisplayName("debit 成功 → 返回扣后余额")
    void debit_ok() {
        when(accountMapper.selectByUserId(USER)).thenReturn(account("500.00"));
        when(accountMapper.debit(eq(USER), eq(new BigDecimal("200.00")), eq(0))).thenReturn(1);

        BigDecimal after = walletService.debit(USER, new BigDecimal("200.00"));

        assertEquals(0, new BigDecimal("300.00").compareTo(after));
    }

    @Test
    @DisplayName("debit 影响行数 0 → 3001（余额不足或并发版本冲突）")
    void debit_insufficient() {
        when(accountMapper.selectByUserId(USER)).thenReturn(account("50.00"));
        when(accountMapper.debit(anyLong(), any(), anyInt())).thenReturn(0);

        ServiceException ex = assertThrows(ServiceException.class,
                () -> walletService.debit(USER, new BigDecimal("100.00")));
        assertEquals(3001, ex.getCode(),
                "影响行数 0 必须视为余额不足 —— 这是并发安全的唯一保证");
    }

    @Test
    @DisplayName("debit 必须带上账户当前 version（乐观锁）")
    void debit_passesVersion() {
        WalletAccountDO acc = account("500.00");
        acc.setVersion(7);
        when(accountMapper.selectByUserId(USER)).thenReturn(acc);
        when(accountMapper.debit(eq(USER), any(), eq(7))).thenReturn(1);

        walletService.debit(USER, new BigDecimal("10.00"));

        verify(accountMapper).debit(USER, new BigDecimal("10.00"), 7);
    }

    @Test
    @DisplayName("debit 余额恰好等于扣款额 → 允许（边界）")
    void debit_exactBalance() {
        when(accountMapper.selectByUserId(USER)).thenReturn(account("100.00"));
        when(accountMapper.debit(anyLong(), any(), anyInt())).thenReturn(1);

        BigDecimal after = walletService.debit(USER, new BigDecimal("100.00"));

        assertEquals(0, BigDecimal.ZERO.compareTo(after), "扣到 0 是合法的");
    }

    // ================= 入账 =================

    @Test
    @DisplayName("credit 成功 → 返回入账后余额")
    void credit_ok() {
        when(accountMapper.selectByUserId(USER)).thenReturn(account("100.00"));
        when(accountMapper.credit(eq(USER), eq(new BigDecimal("50.00")))).thenReturn(1);

        BigDecimal after = walletService.credit(USER, new BigDecimal("50.00"));

        assertEquals(0, new BigDecimal("150.00").compareTo(after));
    }

    @Test
    @DisplayName("credit 影响行数 0 → 抛异常，不静默吞掉")
    void credit_failed() {
        when(accountMapper.selectByUserId(USER)).thenReturn(account("100.00"));
        when(accountMapper.credit(anyLong(), any())).thenReturn(0);

        ServiceException ex = assertThrows(ServiceException.class,
                () -> walletService.credit(USER, new BigDecimal("10.00")));
        assertEquals(3001, ex.getCode());
    }

    // ================= 钱包视图 =================

    @Test
    @DisplayName("getWallet 今日未转 → 额度余量等于日上限")
    void getWallet_noUsage() {
        when(accountMapper.selectByUserId(USER)).thenReturn(account("1000.00"));
        when(transferMapper.sumTodayOutgoing(eq(USER), any())).thenReturn(null);

        WalletService.WalletView v = walletService.getWallet(USER);

        assertEquals(0, new BigDecimal("1000.00").compareTo(v.available()));
        assertEquals(0, TransferLimits.DAILY_LIMIT.compareTo(v.remainQuota()));
    }

    @Test
    @DisplayName("getWallet 已转 4600 → 余量 400")
    void getWallet_withUsage() {
        when(accountMapper.selectByUserId(USER)).thenReturn(account("1000.00"));
        when(transferMapper.sumTodayOutgoing(eq(USER), any()))
                .thenReturn(new BigDecimal("4600.00"));

        WalletService.WalletView v = walletService.getWallet(USER);

        BigDecimal expect = TransferLimits.DAILY_LIMIT.subtract(new BigDecimal("4600.00"));
        assertEquals(0, expect.compareTo(v.remainQuota()));
    }

    @Test
    @DisplayName("getWallet 已超额 → 余量显示 0，不能为负")
    void getWallet_overQuota() {
        when(accountMapper.selectByUserId(USER)).thenReturn(account("1000.00"));
        when(transferMapper.sumTodayOutgoing(eq(USER), any()))
                .thenReturn(new BigDecimal("9999.00"));

        WalletService.WalletView v = walletService.getWallet(USER);

        assertEquals(0, BigDecimal.ZERO.compareTo(v.remainQuota()),
                "超额时余量应钳到 0，前端展示负数会让用户困惑");
    }

    @Test
    @DisplayName("getWallet 返回冻结余额")
    void getWallet_frozen() {
        WalletAccountDO acc = account("2500.00");
        acc.setFrozenAmount(new BigDecimal("500.00"));
        when(accountMapper.selectByUserId(USER)).thenReturn(acc);
        when(transferMapper.sumTodayOutgoing(eq(USER), any())).thenReturn(BigDecimal.ZERO);

        WalletService.WalletView v = walletService.getWallet(USER);

        assertEquals(0, new BigDecimal("500.00").compareTo(v.frozen()),
                "冻结金额要回显，J6 风控冻结场景依赖这个");
    }

    @Test
    @DisplayName("getWallet 查询当日转出时用当天 00:00 作为起点")
    void getWallet_usesTodayStart() {
        when(accountMapper.selectByUserId(USER)).thenReturn(account("100.00"));
        when(transferMapper.sumTodayOutgoing(eq(USER), any())).thenReturn(BigDecimal.ZERO);

        walletService.getWallet(USER);

        verify(transferMapper).sumTodayOutgoing(USER, LocalDate.now().atStartOfDay());
    }
}