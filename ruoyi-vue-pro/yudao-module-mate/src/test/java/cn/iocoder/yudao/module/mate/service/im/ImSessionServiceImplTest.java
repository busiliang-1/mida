package cn.iocoder.yudao.module.mate.service.im;

import cn.iocoder.yudao.module.mate.dal.dataobject.im.ImSessionDO;
import cn.iocoder.yudao.module.mate.dal.dataobject.im.ImSessionMemberDO;
import cn.iocoder.yudao.module.mate.dal.mysql.im.ImMessageMapper;
import cn.iocoder.yudao.module.mate.dal.mysql.im.ImSessionMapper;
import cn.iocoder.yudao.module.mate.dal.mysql.im.ImSessionMemberMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ImSessionServiceImplTest {

    @Mock
    private ImSessionMapper sessionMapper;
    @Mock
    private ImSessionMemberMapper memberMapper;
    @Mock
    private ImMessageMapper messageMapper;
    @InjectMocks
    private ImSessionServiceImpl sessionService;

    @Test
    void createGroupSessionAddsReplacementMemberToExistingSession() {
        when(sessionMapper.selectByDemandId(10L)).thenReturn(session(100L, 2));
        when(memberMapper.selectListBySession(100L)).thenReturn(List.of(member(1L), member(2L)));

        Long sessionId = sessionService.createGroupSession(10L, 1L, List.of(2L, 3L));

        assertEquals(100L, sessionId);
        ArgumentCaptor<ImSessionMemberDO> inserted = ArgumentCaptor.forClass(ImSessionMemberDO.class);
        verify(memberMapper).insert(inserted.capture());
        assertEquals(3L, inserted.getValue().getUserId());
        ArgumentCaptor<ImSessionDO> updated = ArgumentCaptor.forClass(ImSessionDO.class);
        verify(sessionMapper).updateById(updated.capture());
        assertEquals(3, updated.getValue().getMemberCount());
    }

    @Test
    void removeGroupMemberRemovesMembershipAndUpdatesCount() {
        when(sessionMapper.selectByDemandId(10L)).thenReturn(session(100L, 3));

        sessionService.removeGroupMember(10L, 2L, 2);

        verify(memberMapper).deleteBySessionAndUser(100L, 2L);
        ArgumentCaptor<ImSessionDO> updated = ArgumentCaptor.forClass(ImSessionDO.class);
        verify(sessionMapper).updateById(updated.capture());
        assertEquals(2, updated.getValue().getMemberCount());
    }

    @Test
    void removeGroupMemberIgnoresMissingSession() {
        sessionService.removeGroupMember(10L, 2L, 2);

        verify(memberMapper, never()).deleteBySessionAndUser(any(), any());
        verify(sessionMapper, never()).updateById(any(ImSessionDO.class));
    }

    private ImSessionDO session(Long id, int memberCount) {
        return ImSessionDO.builder().sessionId(id).demandId(10L).type(2).memberCount(memberCount).build();
    }

    private ImSessionMemberDO member(Long userId) {
        return ImSessionMemberDO.builder().sessionId(100L).userId(userId).role(0).lastReadSeq(0L).build();
    }
}
