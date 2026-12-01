package cn.iocoder.yudao.module.mate.service.auth;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.mate.dal.dataobject.auth.AuthRecordDO;
import cn.iocoder.yudao.module.mate.dal.dataobject.auth.SysUserDO;
import cn.iocoder.yudao.module.mate.dal.mysql.auth.AuthRecordMapper;
import cn.iocoder.yudao.module.mate.dal.mysql.auth.SysUserMapper;
import cn.iocoder.yudao.module.mate.framework.crypto.PhoneCryptoService;
import cn.iocoder.yudao.module.mate.service.user.CreditService;
import cn.iocoder.yudao.module.system.service.oauth2.OAuth2TokenService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 实名认证留痕与变更审核单测：
 * 首次实名直接通过并只存脱敏要素；同一证件号重复提交幂等；
 * 换证件号必须转人工审核且不降级；审核中不允许再次提交。
 */
@ExtendWith(MockitoExtension.class)
class AuthServiceImplIdentityTest {

    private static final Long USER_ID = 4001L;
    private static final Integer REAL_NAME = 1;

    @Mock
    private SysUserMapper sysUserMapper;
    @Mock
    private AuthRecordMapper authRecordMapper;
    @Mock
    private PhoneCryptoService phoneCryptoService;
    @Mock
    private StringRedisTemplate stringRedisTemplate;
    @Mock
    private MateMailService mateMailService;
    @Mock
    private OAuth2TokenService oauth2TokenService;
    @Mock
    private CreditService creditService;

    @InjectMocks
    private AuthServiceImpl authService;

    private SysUserDO user(int authLevel, int creditScore) {
        return SysUserDO.builder().userId(USER_ID).nickname("小觅")
                .authLevel(authLevel).creditScore(creditScore).build();
    }

    private AuthRecordDO record(long id, int verifyResult, String idCardMask) {
        return AuthRecordDO.builder().recordId(id).userId(USER_ID).authType(REAL_NAME)
                .authLevel(2).verifyResult(verifyResult).idCardMask(idCardMask)
                .realNameMask("张*").build();
    }

    @Test
    void firstRealNameStoresOnlyMaskedIdentity() {
        when(sysUserMapper.selectById(USER_ID)).thenReturn(user(1, 0));
        when(authRecordMapper.selectLatestByResult(USER_ID, REAL_NAME, 1)).thenReturn(null);

        authService.submitVerification(USER_ID, REAL_NAME, "digest", null, "张三", "513401199901011234");

        ArgumentCaptor<AuthRecordDO> captor = ArgumentCaptor.forClass(AuthRecordDO.class);
        verify(authRecordMapper).insert(captor.capture());
        AuthRecordDO saved = captor.getValue();
        assertEquals("张*", saved.getRealNameMask());
        assertEquals("513401********1234", saved.getIdCardMask());
        assertEquals(1, saved.getVerifyResult());
        assertEquals(2, saved.getAuthLevel());
        // 实名通过要落 600 分起点流水
        verify(creditService).change(eq(USER_ID), eq(600), eq(CreditService.BIZ_AUTH), any());
        verify(sysUserMapper).updateById(any(SysUserDO.class));
    }

    @Test
    void sameIdCardIsIdempotent() {
        when(sysUserMapper.selectById(USER_ID)).thenReturn(user(2, 600));
        when(authRecordMapper.selectLatestByResult(USER_ID, REAL_NAME, 1))
                .thenReturn(record(9001L, 1, "513401********1234"));

        Long recordId = authService.submitVerification(USER_ID, REAL_NAME, "digest", null,
                "张三", "513401199901011234");

        assertEquals(9001L, recordId);
        verify(authRecordMapper, never()).insert(any(AuthRecordDO.class));
    }

    @Test
    void changedIdCardGoesToManualReviewWithoutDowngrade() {
        when(sysUserMapper.selectById(USER_ID)).thenReturn(user(2, 600));
        when(authRecordMapper.selectLatestByResult(USER_ID, REAL_NAME, 1))
                .thenReturn(record(9001L, 1, "513401********1234"));
        when(authRecordMapper.selectLatest(USER_ID, REAL_NAME))
                .thenReturn(record(9001L, 1, "513401********1234"));

        authService.submitVerification(USER_ID, REAL_NAME, "digest", null,
                "李四", "513401199901015678");

        ArgumentCaptor<AuthRecordDO> captor = ArgumentCaptor.forClass(AuthRecordDO.class);
        verify(authRecordMapper).insert(captor.capture());
        assertEquals(3, captor.getValue().getVerifyResult());
        assertEquals("李*", captor.getValue().getRealNameMask());
        assertEquals("513401********5678", captor.getValue().getIdCardMask());
        // 原认证继续有效：等级不动、也不再补信用分
        verify(sysUserMapper, never()).updateById(any(SysUserDO.class));
        verify(creditService, never()).change(anyLong(), anyInt(), anyString(), anyString());
    }

    @Test
    void pendingChangeRejectsAnotherSubmit() {
        when(sysUserMapper.selectById(USER_ID)).thenReturn(user(2, 600));
        when(authRecordMapper.selectLatestByResult(USER_ID, REAL_NAME, 1))
                .thenReturn(record(9001L, 1, "513401********1234"));
        when(authRecordMapper.selectLatest(USER_ID, REAL_NAME))
                .thenReturn(record(9002L, 3, "513401********5678"));

        ServiceException ex = assertThrows(ServiceException.class,
                () -> authService.submitVerification(USER_ID, REAL_NAME, "digest", null,
                        "王五", "513401199901019999"));
        assertEquals(1001011, ex.getCode());
    }

    @Test
    void identityStatusReportsMaskedInfoAndPendingFlag() {
        AuthRecordDO passed = record(9001L, 1, "513401********1234");
        when(authRecordMapper.selectLatestByResult(USER_ID, REAL_NAME, 1)).thenReturn(passed);
        when(authRecordMapper.selectLatest(USER_ID, REAL_NAME)).thenReturn(passed);

        AuthService.IdentityStatus status = authService.getIdentityStatus(USER_ID);
        assertTrue(status.verified());
        assertEquals("张*", status.realNameMask());
        assertEquals("513401********1234", status.idCardMask());
        assertFalse(status.pendingChange());

        when(authRecordMapper.selectLatest(USER_ID, REAL_NAME)).thenReturn(record(9002L, 3, "513401********5678"));
        AuthService.IdentityStatus pending = authService.getIdentityStatus(USER_ID);
        assertTrue(pending.pendingChange());
        assertEquals(9002L, pending.pendingRecordId());
    }

    @Test
    void identityStatusWithoutRealNameIsUnverified() {
        when(authRecordMapper.selectLatestByResult(USER_ID, REAL_NAME, 1)).thenReturn(null);
        when(authRecordMapper.selectLatest(USER_ID, REAL_NAME)).thenReturn(null);

        AuthService.IdentityStatus status = authService.getIdentityStatus(USER_ID);
        assertFalse(status.verified());
        assertNull(status.realNameMask());
        assertFalse(status.pendingChange());
    }
}
