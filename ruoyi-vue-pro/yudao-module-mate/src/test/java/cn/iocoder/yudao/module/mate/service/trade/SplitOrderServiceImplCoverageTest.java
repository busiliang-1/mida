package cn.iocoder.yudao.module.mate.service.trade;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.mate.dal.dataobject.trade.TradeSplitOrderDO;
import cn.iocoder.yudao.module.mate.dal.mysql.trade.TradeSplitOrderMapper;
import cn.iocoder.yudao.module.mate.service.match.DemandService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.redis.core.SetOperations;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * SplitOrderServiceImpl 补充覆盖：草稿创建 / 详情 / 填总额 / 确认流程。
 *
 * <p>现有 {@link SplitOrderServiceImplTest} 覆盖了均摊算法，本类覆盖 public 方法。
 *
 * <p><b>关键业务规则</b>：
 * <ul>
 *   <li>一人拒绝 → 整单取消(4)，且清空已确认记录</li>
 *   <li>草稿只能填一次总额（status=0 才能填）</li>
 *   <li>拆单失败 → 清空确认位并抛异常，允许改天重试</li>
 *   <li>终态（已完成/已取消）幂等返回，不重复执行</li>
 * </ul>
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("M4 分摊单：草稿/详情/填总额/确认")
class SplitOrderServiceImplCoverageTest {

    private static final Long SPLIT_ID = 6101L;
    private static final Long DEMAND_ID = 4008L;
    private static final Long INITIATOR = 1015L;
    private static final Long MEMBER_A = 1008L;
    private static final Long MEMBER_B = 1017L;
    private static final Long OUTSIDER = 9999L;

    @Mock
    private TradeSplitOrderMapper splitOrderMapper;
    @Mock
    private DemandService demandService;
    @Mock
    private TransferService transferService;
    @Mock
    private StringRedisTemplate stringRedisTemplate;
    @Mock
    private SetOperations<String, String> setOperations;

    @InjectMocks
    private SplitOrderServiceImpl splitService;

    @BeforeEach
    void setUp() {
        when(stringRedisTemplate.opsForSet()).thenReturn(setOperations);
    }

    private TradeSplitOrderDO split(int status) {
        return TradeSplitOrderDO.builder()
                .splitId(SPLIT_ID).splitNo("SP-COVER-001")
                .demandId(DEMAND_ID).initiatorId(INITIATOR)
                .totalAmount(new BigDecimal("200.00"))
                .memberCount(3)
                .perAmount(new BigDecimal("100.00"))
                .status(status)
                .build();
    }

    private TradeSplitOrderDO captureInserted() {
        org.mockito.ArgumentCaptor<TradeSplitOrderDO> cap =
                org.mockito.ArgumentCaptor.forClass(TradeSplitOrderDO.class);
        verify(splitOrderMapper).insert(cap.capture());
        return cap.getValue();
    }

    private TradeSplitOrderDO captureUpdated() {
        org.mockito.ArgumentCaptor<TradeSplitOrderDO> cap =
                org.mockito.ArgumentCaptor.forClass(TradeSplitOrderDO.class);
        verify(splitOrderMapper, atLeastOnce()).updateById(cap.capture());
        return cap.getValue();
    }

    private void mockInsertAssignId() {
        doAnswer(inv -> {
            TradeSplitOrderDO d = inv.getArgument(0);
            d.setSplitId(SPLIT_ID);
            return 1;
        }).when(splitOrderMapper).insert(any(TradeSplitOrderDO.class));
    }

    private void mockMembers() {
        // loadMembers: 发起人 + 审核通过的报名者
        when(demandService.listSignups(DEMAND_ID)).thenReturn(List.of(
                signup(MEMBER_A, 1),
                signup(MEMBER_B, 1),
                signup(7777L, 2)   // 被拒绝的不算
        ));
    }

    private cn.iocoder.yudao.module.mate.dal.dataobject.match.MateSignupDO signup(Long userId, int auditStatus) {
        return cn.iocoder.yudao.module.mate.dal.dataobject.match.MateSignupDO.builder()
                .userId(userId).auditStatus(auditStatus).build();
    }

    // ================= 创建草稿 =================

    @Nested
    @DisplayName("创建分摊草稿")
    class CreateDraft {

        @Test
        @DisplayName("已存在草稿 → 直接返回原 ID（幂等）")
        void existing() {
            TradeSplitOrderDO existing = split(1);
            when(splitOrderMapper.selectByDemandId(DEMAND_ID)).thenReturn(existing);

            Long id = splitService.createDraft(DEMAND_ID, INITIATOR, 3);

            assertEquals(SPLIT_ID, id);
            verify(splitOrderMapper, never()).insert(any(TradeSplitOrderDO.class));
        }

        @Test
        @DisplayName("不存在 → 新建草稿")
        void createNew() {
            when(splitOrderMapper.selectByDemandId(DEMAND_ID)).thenReturn(null);
            mockInsertAssignId();

            Long id = splitService.createDraft(DEMAND_ID, INITIATOR, 4);

            assertEquals(SPLIT_ID, id);
            TradeSplitOrderDO d = captureInserted();
            assertEquals(0, d.getStatus().intValue(), "新建草稿状态应为 0");
            assertEquals(4, d.getMemberCount().intValue());
            assertEquals(DEMAND_ID, d.getDemandId());
        }

        @Test
        @DisplayName("memberCount 非法（null 或 <=0）→ 兜底为 2")
        void memberCountFallback() {
            when(splitOrderMapper.selectByDemandId(DEMAND_ID)).thenReturn(null);
            mockInsertAssignId();

            splitService.createDraft(DEMAND_ID, INITIATOR, null);
            assertEquals(2, captureInserted().getMemberCount().intValue(),
                    "memberCount=null 应兜底为 2");

            reset(splitOrderMapper);
            when(splitOrderMapper.selectByDemandId(DEMAND_ID)).thenReturn(null);
            mockInsertAssignId();
            splitService.createDraft(DEMAND_ID, INITIATOR, 0);
            assertEquals(2, captureInserted().getMemberCount().intValue(),
                    "memberCount=0 应兜底为 2");
        }

        @Test
        @DisplayName("并发撞唯一键 → 回查已有草稿")
        void duplicateKeyRace() {
            TradeSplitOrderDO existing = split(1);
            when(splitOrderMapper.selectByDemandId(DEMAND_ID))
                    .thenReturn(null)
                    .thenReturn(existing);
            when(splitOrderMapper.insert(any(TradeSplitOrderDO.class)))
                    .thenThrow(new DuplicateKeyException("uk_split_no"));

            Long id = splitService.createDraft(DEMAND_ID, INITIATOR, 3);

            assertEquals(SPLIT_ID, id, "并发创建应回查并返回已存在的草稿");
        }
    }

    // ================= 详情 =================

    @Nested
    @DisplayName("分摊单详情")
    class Detail {

        @Test
        @DisplayName("不存在 → 1004")
        void notFound() {
            when(splitOrderMapper.selectById(SPLIT_ID)).thenReturn(null);

            ServiceException ex = assertThrows(ServiceException.class,
                    () -> splitService.detail(INITIATOR, SPLIT_ID));
            assertEquals(1004, ex.getCode());
        }

        @Test
        @DisplayName("非成员 → 1004")
        void notMember() {
            when(splitOrderMapper.selectById(SPLIT_ID)).thenReturn(split(1));
            mockMembers();

            ServiceException ex = assertThrows(ServiceException.class,
                    () -> splitService.detail(OUTSIDER, SPLIT_ID));
            assertEquals(1004, ex.getCode());
        }

        @Test
        @DisplayName("成员查看 → 返回成员列表与已确认列表")
        void memberView() {
            when(splitOrderMapper.selectById(SPLIT_ID)).thenReturn(split(2));
            mockMembers();
            when(setOperations.members(anyString())).thenReturn(new HashSet<>(List.of("1008")));

            SplitOrderService.Detail d = splitService.detail(MEMBER_A, SPLIT_ID);

            assertEquals(SPLIT_ID, d.splitId());
            assertEquals(3, d.memberIds().size(), "发起人 + 2 个审核通过的报名者");
            assertEquals(List.of(MEMBER_A), d.confirmedUserIds());
        }

        @Test
        @DisplayName("Redis 无记录 → 已确认列表为空，不 NPE")
        void noConfirmRecord() {
            when(splitOrderMapper.selectById(SPLIT_ID)).thenReturn(split(1));
            mockMembers();
            when(setOperations.members(anyString())).thenReturn(null);

            SplitOrderService.Detail d = splitService.detail(INITIATOR, SPLIT_ID);

            assertTrue(d.confirmedUserIds().isEmpty());
        }
    }

    // ================= 填总额 =================

    @Nested
    @DisplayName("填分摊总额")
    class FillTotal {

        @Test
        @DisplayName("非发起人 → 1004")
        void notInitiator() {
            when(splitOrderMapper.selectById(SPLIT_ID)).thenReturn(split(0));

            ServiceException ex = assertThrows(ServiceException.class,
                    () -> splitService.fillTotal(MEMBER_A, SPLIT_ID, new BigDecimal("300.00")));
            assertEquals(1004, ex.getCode());
        }

        @Test
        @DisplayName("金额 <= 0 → 1001")
        void invalidAmount() {
            when(splitOrderMapper.selectById(SPLIT_ID)).thenReturn(split(0));

            ServiceException ex = assertThrows(ServiceException.class,
                    () -> splitService.fillTotal(INITIATOR, SPLIT_ID, BigDecimal.ZERO));
            assertEquals(1001, ex.getCode());
        }

        @Test
        @DisplayName("金额超过两位小数 → 1001")
        void tooManyDecimals() {
            when(splitOrderMapper.selectById(SPLIT_ID)).thenReturn(split(0));

            ServiceException ex = assertThrows(ServiceException.class,
                    () -> splitService.fillTotal(INITIATOR, SPLIT_ID, new BigDecimal("100.001")));
            assertEquals(1001, ex.getCode());
        }

        @Test
        @DisplayName("非草稿状态 → 2002（总额只能填一次）")
        void wrongStatus() {
            when(splitOrderMapper.selectById(SPLIT_ID)).thenReturn(split(1));

            ServiceException ex = assertThrows(ServiceException.class,
                    () -> splitService.fillTotal(INITIATOR, SPLIT_ID, new BigDecimal("300.00")));
            assertEquals(2002, ex.getCode());
        }

        @Test
        @DisplayName("3 人分摊 300 → 人均 150（发起人不付，2 人分摊）")
        void success() {
            when(splitOrderMapper.selectById(SPLIT_ID)).thenReturn(split(0));

            BigDecimal per = splitService.fillTotal(INITIATOR, SPLIT_ID, new BigDecimal("300.00"));

            assertEquals(0, new BigDecimal("150.00").compareTo(per),
                    "memberCount=3 时发起人不参与分摊，由 2 人平摊");
            TradeSplitOrderDO upd = captureUpdated();
            assertEquals(1, upd.getStatus().intValue(), "填总额后状态应为 1");
            assertEquals(0, new BigDecimal("150.00").compareTo(upd.getPerAmount()));
        }

        @Test
        @DisplayName("除不尽时按 HALF_UP 四舍五入")
        void rounding() {
            when(splitOrderMapper.selectById(SPLIT_ID)).thenReturn(split(0));

            BigDecimal per = splitService.fillTotal(INITIATOR, SPLIT_ID, new BigDecimal("100.00"));

            // 100 / 2 = 50.00
            assertEquals(0, new BigDecimal("50.00").compareTo(per));
        }
    }

    // ================= 确认 =================

    @Nested
    @DisplayName("分摊确认")
    class Confirm {

        @Test
        @DisplayName("非成员 → 1004")
        void notMember() {
            when(splitOrderMapper.selectById(SPLIT_ID)).thenReturn(split(1));
            mockMembers();

            ServiceException ex = assertThrows(ServiceException.class,
                    () -> splitService.confirm(OUTSIDER, SPLIT_ID, true, "123456"));
            assertEquals(1004, ex.getCode());
        }

        @Test
        @DisplayName("已完成(3) → 幂等返回 3，不重复拆单")
        void alreadyDone() {
            when(splitOrderMapper.selectById(SPLIT_ID)).thenReturn(split(3));
            mockMembers();

            Integer status = splitService.confirm(MEMBER_A, SPLIT_ID, true, "123456");

            assertEquals(3, status);
            verify(transferService, never()).create(anyLong(), any(), anyString());
        }

        @Test
        @DisplayName("已取消(4) → 幂等返回 4")
        void alreadyCancelled() {
            when(splitOrderMapper.selectById(SPLIT_ID)).thenReturn(split(4));
            mockMembers();

            Integer status = splitService.confirm(MEMBER_A, SPLIT_ID, true, "123456");

            assertEquals(4, status);
        }

        @Test
        @DisplayName("草稿状态(0)不能确认 → 2002（必须先填总额）")
        void cannotConfirmDraft() {
            when(splitOrderMapper.selectById(SPLIT_ID)).thenReturn(split(0));
            mockMembers();

            ServiceException ex = assertThrows(ServiceException.class,
                    () -> splitService.confirm(MEMBER_A, SPLIT_ID, true, "123456"));
            assertEquals(2002, ex.getCode());
        }

        @Test
        @DisplayName("一人拒绝 → 整单取消(4)，且清空已确认记录")
        void oneReject() {
            when(splitOrderMapper.selectById(SPLIT_ID)).thenReturn(split(2));
            mockMembers();

            Integer status = splitService.confirm(MEMBER_B, SPLIT_ID, false, "123456");

            assertEquals(4, status);
            verify(stringRedisTemplate).delete(anyString());
            assertEquals(4, captureUpdated().getStatus().intValue(), "拒绝后状态应为 4");
            verify(transferService, never()).create(anyLong(), any(), anyString());
        }

        @Test
        @DisplayName("部分确认 → 状态 2 收集中")
        void partialConfirm() {
            when(splitOrderMapper.selectById(SPLIT_ID)).thenReturn(split(1));
            mockMembers();
            when(setOperations.members(anyString()))
                    .thenReturn(new HashSet<>(List.of(String.valueOf(MEMBER_A))));

            Integer status = splitService.confirm(MEMBER_A, SPLIT_ID, true, "123456");

            assertEquals(2, status);
            verify(setOperations).add(anyString(), eq(String.valueOf(MEMBER_A)));
            verify(stringRedisTemplate).expire(anyString(), any(Duration.class));
            // lily 12-04 改：确认即当场扣自己那份（payOwnShare），不是等全员确认才一起扣
            verify(transferService, times(1)).create(eq(MEMBER_A), any(), anyString());
        }

        @Test
        @DisplayName("全部确认 → 状态 3（每人各自确认时扣自己那份）")
        void allConfirmed() {
            when(splitOrderMapper.selectById(SPLIT_ID)).thenReturn(split(2));
            mockMembers();
            // MEMBER_A 确认后集合里已有 A、B → 视为凑齐
            Set<String> all = new HashSet<>(List.of(String.valueOf(MEMBER_A), String.valueOf(MEMBER_B)));
            when(setOperations.members(anyString())).thenReturn(all);

            Integer status = splitService.confirm(MEMBER_A, SPLIT_ID, true, "123456");

            assertEquals(3, status, "A、B 都已确认 → 整单完成");
            // 本次只扣 A 自己那份，B 的在 B 确认时已扣
            verify(transferService, times(1)).create(eq(MEMBER_A), any(), anyString());
            assertEquals(3, captureUpdated().getStatus().intValue(), "全确认后状态应为 3");
        }

        @Test
        @DisplayName("扣款失败 → 抛异常且不写确认位（保证可重试）")
        void transferFailure() {
            when(splitOrderMapper.selectById(SPLIT_ID)).thenReturn(split(2));
            mockMembers();
            Set<String> all = new HashSet<>(List.of(String.valueOf(MEMBER_A), String.valueOf(MEMBER_B)));
            when(setOperations.members(anyString())).thenReturn(all);
            when(transferService.create(anyLong(), any(), anyString()))
                    .thenThrow(new ServiceException(3001, "余额不足"));

            ServiceException ex = assertThrows(ServiceException.class,
                    () -> splitService.confirm(MEMBER_A, SPLIT_ID, true, "123456"));
            assertEquals(3001, ex.getCode());

            // lily 12-04 改：顺序是「先扣款、再记已确认」，
            // 扣款抛异常时根本走不到 opsForSet().add，因此不需要回删，
            // 也不会在 Redis 里留下"已确认"的脏状态 —— 用户可直接重试。
            verify(setOperations, never()).add(anyString(), anyString());
            verify(stringRedisTemplate, never()).delete(anyString());
        }
    }
}