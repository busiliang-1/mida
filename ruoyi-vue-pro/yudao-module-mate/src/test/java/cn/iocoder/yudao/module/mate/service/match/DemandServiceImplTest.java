package cn.iocoder.yudao.module.mate.service.match;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.mate.event.DemandMemberExitedEvent;
import cn.iocoder.yudao.module.mate.dal.dataobject.match.MateDemandDO;
import cn.iocoder.yudao.module.mate.dal.dataobject.match.MateSignupDO;
import cn.iocoder.yudao.module.mate.dal.mysql.match.MateDemandMapper;
import cn.iocoder.yudao.module.mate.dal.mysql.match.MateSignupMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.context.ApplicationEventPublisher;

import java.util.List;

import static cn.iocoder.yudao.module.mate.enums.DemandStatusEnum.CLOSED;
import static cn.iocoder.yudao.module.mate.enums.DemandStatusEnum.FORMED;
import static cn.iocoder.yudao.module.mate.enums.DemandStatusEnum.ONGOING;
import static cn.iocoder.yudao.module.mate.enums.DemandStatusEnum.RECRUITING;
import static cn.iocoder.yudao.module.mate.enums.ErrorCodeConstants.DEMAND_STATUS_INVALID;
import static cn.iocoder.yudao.module.mate.enums.ErrorCodeConstants.PARAM_INVALID;
import static cn.iocoder.yudao.module.mate.enums.ErrorCodeConstants.RESOURCE_OWNER_MISMATCH;
import static cn.iocoder.yudao.module.mate.enums.ErrorCodeConstants.RESOURCE_STATUS_INVALID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DemandServiceImplTest {

    @Mock
    private MateDemandMapper demandMapper;
    @Mock
    private MateSignupMapper signupMapper;
    @Mock
    private RedissonClient redissonClient;
    @Mock
    private RLock lock;
    @Mock
    private ApplicationEventPublisher eventPublisher;
    @InjectMocks
    private DemandServiceImpl demandService;

    @BeforeEach
    void setUp() {
        lenient().when(redissonClient.getLock("lock:signup:10")).thenReturn(lock);
    }

    @Test
    void quitDemandRejectsOngoingDemand() {
        when(demandMapper.selectById(10L)).thenReturn(demand(10L, 1L, ONGOING.getStatus()));

        ServiceException ex = assertThrows(ServiceException.class,
                () -> demandService.quitDemand(2L, 10L));

        assertEquals(DEMAND_STATUS_INVALID.getCode(), ex.getCode());
        verify(signupMapper, never()).updateById(any(MateSignupDO.class));
    }

    @Test
    void quitDemandReturnsFormedDemandToRecruiting() {
        when(demandMapper.selectById(10L)).thenReturn(
                demand(10L, 1L, FORMED.getStatus()), demand(10L, 1L, FORMED.getStatus()));
        when(signupMapper.selectByDemandAndUser(10L, 2L)).thenReturn(
                MateSignupDO.builder().signupId(20L).demandId(10L).userId(2L).auditStatus(1).build());
        when(signupMapper.selectPassedCount(10L)).thenReturn(0L);

        demandService.quitDemand(2L, 10L);

        ArgumentCaptor<MateDemandDO> update = ArgumentCaptor.forClass(MateDemandDO.class);
        verify(demandMapper).updateById(update.capture());
        assertEquals(RECRUITING.getStatus(), update.getValue().getStatus());
        assertEquals(1, update.getValue().getJoinedCount());
    }

    @Test
    void quitDemandPublishesMemberExitedEvent() {
        when(demandMapper.selectById(10L)).thenReturn(
                demand(10L, 1L, FORMED.getStatus()), demand(10L, 1L, FORMED.getStatus()));
        when(signupMapper.selectByDemandAndUser(10L, 2L)).thenReturn(
                MateSignupDO.builder().signupId(20L).demandId(10L).userId(2L).auditStatus(1).build());
        when(signupMapper.selectPassedCount(10L)).thenReturn(1L);

        demandService.quitDemand(2L, 10L);

        ArgumentCaptor<Object> event = ArgumentCaptor.forClass(Object.class);
        verify(eventPublisher).publishEvent(event.capture());
        DemandMemberExitedEvent exited = (DemandMemberExitedEvent) event.getValue();
        assertEquals(10L, exited.demandId());
        assertEquals(2L, exited.userId());
        assertEquals(2, exited.memberCount());
    }

    @Test
    void offDemandRejectsIllegalTransition() {
        when(demandMapper.selectById(10L)).thenReturn(demand(10L, 1L, ONGOING.getStatus()));

        ServiceException ex = assertThrows(ServiceException.class, () -> demandService.offDemand(10L));

        assertEquals(DEMAND_STATUS_INVALID.getCode(), ex.getCode());
        verify(demandMapper, never()).updateById(any(MateDemandDO.class));
    }

    @Test
    void offDemandClosesRecruitingDemand() {
        when(demandMapper.selectById(10L)).thenReturn(demand(10L, 1L, RECRUITING.getStatus()));

        demandService.offDemand(10L);

        ArgumentCaptor<MateDemandDO> update = ArgumentCaptor.forClass(MateDemandDO.class);
        verify(demandMapper).updateById(update.capture());
        assertEquals(CLOSED.getStatus(), update.getValue().getStatus());
    }

    @Test
    void reviewSignupRejectsAlreadyExitedSignup() {
        when(demandMapper.selectById(10L)).thenReturn(demand(10L, 1L, RECRUITING.getStatus()));
        when(signupMapper.selectById(20L)).thenReturn(
                MateSignupDO.builder().signupId(20L).demandId(10L).userId(2L).auditStatus(3).build());

        ServiceException ex = assertThrows(ServiceException.class,
                () -> demandService.reviewSignup(1L, 10L, 20L, 1));

        assertEquals(RESOURCE_STATUS_INVALID.getCode(), ex.getCode());
        verify(signupMapper, never()).updateById(any(MateSignupDO.class));
    }

    @Test
    void cursorPageRejectsInvalidCursor() {
        ServiceException ex = assertThrows(ServiceException.class,
                () -> demandService.cursorPage("not-a-number", 10, null, null, null));

        assertEquals(PARAM_INVALID.getCode(), ex.getCode());
    }

    @Test
    void cursorPageRejectsNonPositiveSize() {
        ServiceException ex = assertThrows(ServiceException.class,
                () -> demandService.cursorPage(null, 0, null, null, null));

        assertEquals(PARAM_INVALID.getCode(), ex.getCode());
    }

    @Test
    void cursorPageClampsOversizedPage() {
        doReturn(List.of()).when(demandMapper).selectCursorList(any(), anyInt(), any(), any(), any());

        demandService.cursorPage(null, 100, null, null, null);

        verify(demandMapper).selectCursorList(isNull(), eq(50), isNull(), isNull(), isNull());
    }

    @Test
    void cursorPageRejectsNegativeCursor() {
        ServiceException ex = assertThrows(ServiceException.class,
                () -> demandService.cursorPage("-1", 10, null, null, null));

        assertEquals(PARAM_INVALID.getCode(), ex.getCode());
    }

    @Test
    void reviewSignupRejectsInvalidAction() {
        ServiceException ex = assertThrows(ServiceException.class,
                () -> demandService.reviewSignup(1L, 10L, 20L, 3));

        assertEquals(PARAM_INVALID.getCode(), ex.getCode());
    }

    @Test
    void listSignupsRejectsNonPublisher() {
        when(demandMapper.selectById(10L)).thenReturn(demand(10L, 1L, RECRUITING.getStatus()));

        ServiceException ex = assertThrows(ServiceException.class,
                () -> demandService.listDemandSignups(2L, 10L));

        assertEquals(RESOURCE_OWNER_MISMATCH.getCode(), ex.getCode());
        verify(signupMapper, never()).selectListByDemand(10L);
    }

    @Test
    void listSignupsAllowsPublisher() {
        when(demandMapper.selectById(10L)).thenReturn(demand(10L, 1L, RECRUITING.getStatus()));

        demandService.listDemandSignups(1L, 10L);

        verify(signupMapper).selectListByDemand(10L);
    }

    @Test
    void mySignupStatusReturnsAuditStatus() {
        when(signupMapper.selectByDemandAndUser(10L, 2L)).thenReturn(
                MateSignupDO.builder().signupId(20L).demandId(10L).userId(2L).auditStatus(1).build());

        assertEquals(1, demandService.mySignupStatus(2L, 10L));
    }

    @Test
    void mySignupStatusReturnsNullWhenNotSignedUp() {
        when(signupMapper.selectByDemandAndUser(10L, 2L)).thenReturn(null);

        assertEquals(null, demandService.mySignupStatus(2L, 10L));
    }

    @Test
    void quitFormedDemandAutoFillsEarliestPendingSignup() {
        MateDemandDO formed = MateDemandDO.builder().demandId(10L).publisherId(1L)
                .status(FORMED.getStatus()).needCount(2).feeMode(1).build();
        when(demandMapper.selectById(10L)).thenReturn(formed, formed);
        when(signupMapper.selectByDemandAndUser(10L, 2L)).thenReturn(
                MateSignupDO.builder().signupId(20L).demandId(10L).userId(2L).auditStatus(1).build());
        when(signupMapper.selectPassedCount(10L)).thenReturn(0L, 1L);
        when(signupMapper.selectFirstPending(10L)).thenReturn(
                MateSignupDO.builder().signupId(30L).demandId(10L).userId(3L).auditStatus(0).build());

        demandService.quitDemand(2L, 10L);

        ArgumentCaptor<MateSignupDO> signupUpdate = ArgumentCaptor.forClass(MateSignupDO.class);
        verify(signupMapper, org.mockito.Mockito.times(2)).updateById(signupUpdate.capture());
        assertEquals(3, signupUpdate.getAllValues().get(0).getAuditStatus()); // 退出者
        assertEquals(1, signupUpdate.getAllValues().get(1).getAuditStatus()); // 候补转正
        assertEquals(30L, signupUpdate.getAllValues().get(1).getSignupId());
        ArgumentCaptor<MateDemandDO> demandUpdate = ArgumentCaptor.forClass(MateDemandDO.class);
        verify(demandMapper).updateById(demandUpdate.capture());
        assertEquals(FORMED.getStatus(), demandUpdate.getValue().getStatus());
        assertEquals(2, demandUpdate.getValue().getJoinedCount());
        ArgumentCaptor<Object> events = ArgumentCaptor.forClass(Object.class);
        verify(eventPublisher, org.mockito.Mockito.times(2)).publishEvent(events.capture());
        assertEquals(DemandMemberExitedEvent.class, events.getAllValues().get(0).getClass());
        assertEquals(cn.iocoder.yudao.module.mate.event.DemandFormedEvent.class, events.getAllValues().get(1).getClass());
    }

    @Test
    void quitFormedDemandWithoutPendingReturnsToRecruiting() {
        when(demandMapper.selectById(10L)).thenReturn(
                demand(10L, 1L, FORMED.getStatus()), demand(10L, 1L, FORMED.getStatus()));
        when(signupMapper.selectByDemandAndUser(10L, 2L)).thenReturn(
                MateSignupDO.builder().signupId(20L).demandId(10L).userId(2L).auditStatus(1).build());
        when(signupMapper.selectPassedCount(10L)).thenReturn(0L);
        when(signupMapper.selectFirstPending(10L)).thenReturn(null);

        demandService.quitDemand(2L, 10L);

        ArgumentCaptor<MateDemandDO> update = ArgumentCaptor.forClass(MateDemandDO.class);
        verify(demandMapper).updateById(update.capture());
        assertEquals(RECRUITING.getStatus(), update.getValue().getStatus());
    }

    private MateDemandDO demand(Long id, Long publisherId, Integer status) {
        return MateDemandDO.builder().demandId(id).publisherId(publisherId).status(status).needCount(3).build();
    }
}
