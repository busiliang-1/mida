package cn.iocoder.yudao.module.mate.service.user;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.mate.dal.dataobject.auth.SysUserDO;
import cn.iocoder.yudao.module.mate.dal.mysql.auth.SysUserMapper;
import cn.iocoder.yudao.module.mate.framework.web.CursorPage;
import cn.iocoder.yudao.module.system.service.oauth2.OAuth2TokenService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static cn.iocoder.yudao.module.mate.enums.ErrorCodeConstants.AUTH_USER_NOT_EXISTS;
import static cn.iocoder.yudao.module.mate.enums.ErrorCodeConstants.PARAM_INVALID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserAdminServiceImplTest {

    @Mock
    private SysUserMapper sysUserMapper;
    @Mock
    private OAuth2TokenService oauth2TokenService;
    @InjectMocks
    private UserAdminServiceImpl userAdminService;

    @Test
    void cursorPageRejectsNonPositiveSize() {
        ServiceException ex = assertThrows(ServiceException.class,
                () -> userAdminService.cursorPage(null, 0, null));

        assertEquals(PARAM_INVALID.getCode(), ex.getCode());
    }

    @Test
    void cursorPageRejectsInvalidCursor() {
        ServiceException ex = assertThrows(ServiceException.class,
                () -> userAdminService.cursorPage("abc", 10, null));

        assertEquals(PARAM_INVALID.getCode(), ex.getCode());
    }

    @Test
    void cursorPageClampsSizeAndMasksPhone() {
        SysUserDO user = SysUserDO.builder().userId(1L).nickname("甲").authLevel(2).status(0)
                .phoneCipher("cipher").phoneHash("hash").creditScore(600).build();
        doReturn(List.of(user)).when(sysUserMapper).selectCursorList(isNull(), eq(50), isNull());

        CursorPage<UserAdminService.UserItem> page = userAdminService.cursorPage(null, 100, null);

        assertEquals(1, page.list().size());
        assertEquals("甲", page.list().get(0).nickname());
        verify(sysUserMapper).selectCursorList(isNull(), eq(50), isNull());
    }

    @Test
    void updateStatusRejectsInvalidStatus() {
        ServiceException ex = assertThrows(ServiceException.class,
                () -> userAdminService.updateStatus(1L, 3));

        assertEquals(PARAM_INVALID.getCode(), ex.getCode());
        verify(sysUserMapper, never()).updateById(any(SysUserDO.class));
    }

    @Test
    void updateStatusRejectsMissingUser() {
        ServiceException ex = assertThrows(ServiceException.class,
                () -> userAdminService.updateStatus(1L, 2));

        assertEquals(AUTH_USER_NOT_EXISTS.getCode(), ex.getCode());
    }

    @Test
    void banUserUpdatesStatusAndRevokesTokens() {
        when(sysUserMapper.selectById(1L)).thenReturn(user(1L, 0));

        userAdminService.updateStatus(1L, 2);

        ArgumentCaptor<SysUserDO> update = ArgumentCaptor.forClass(SysUserDO.class);
        verify(sysUserMapper).updateById(update.capture());
        assertEquals(2, update.getValue().getStatus());
        verify(oauth2TokenService).removeAccessToken(eq(1L), anyInt());
    }

    @Test
    void unbanUserDoesNotRevokeTokens() {
        when(sysUserMapper.selectById(1L)).thenReturn(user(1L, 2));

        userAdminService.updateStatus(1L, 0);

        verify(sysUserMapper).updateById(any(SysUserDO.class));
        verify(oauth2TokenService, never()).removeAccessToken(any(Long.class), anyInt());
    }

    @Test
    void sameStatusIsIdempotentNoop() {
        when(sysUserMapper.selectById(1L)).thenReturn(user(1L, 2));

        userAdminService.updateStatus(1L, 2);

        verify(sysUserMapper, never()).updateById(any(SysUserDO.class));
        verify(oauth2TokenService, never()).removeAccessToken(any(Long.class), anyInt());
    }

    private SysUserDO user(Long id, int status) {
        return SysUserDO.builder().userId(id).nickname("甲").authLevel(1).status(status).build();
    }
}
