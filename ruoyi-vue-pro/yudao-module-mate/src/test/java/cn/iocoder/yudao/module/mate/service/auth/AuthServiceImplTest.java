package cn.iocoder.yudao.module.mate.service.auth;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.mate.dal.dataobject.auth.AuthRecordDO;
import cn.iocoder.yudao.module.mate.dal.dataobject.auth.SysUserDO;
import cn.iocoder.yudao.module.mate.dal.mysql.auth.AuthRecordMapper;
import cn.iocoder.yudao.module.mate.dal.mysql.auth.SysUserMapper;
import cn.iocoder.yudao.module.mate.framework.crypto.PhoneCryptoService;
import cn.iocoder.yudao.module.system.dal.dataobject.oauth2.OAuth2AccessTokenDO;
import cn.iocoder.yudao.module.system.service.oauth2.OAuth2TokenService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.util.concurrent.TimeUnit;

import static cn.iocoder.yudao.module.mate.enums.ErrorCodeConstants.AUTH_RECORD_NOT_EXISTS;
import static cn.iocoder.yudao.module.mate.enums.ErrorCodeConstants.RESOURCE_OWNER_MISMATCH;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceImplTest {

    @Mock
    private SysUserMapper sysUserMapper;
    @Mock
    private AuthRecordMapper authRecordMapper;
    @Mock
    private PhoneCryptoService phoneCryptoService;
    @Mock
    private StringRedisTemplate stringRedisTemplate;
    @Mock
    private ValueOperations<String, String> valueOperations;
    @Mock
    private OAuth2TokenService oauth2TokenService;
    @InjectMocks
    private AuthServiceImpl authService;

    @Test
    void smsCodeRedisKeyDoesNotContainPlaintextPhone() {
        when(phoneCryptoService.hash("13800000000")).thenReturn("phone-hash");
        when(stringRedisTemplate.opsForValue()).thenReturn(valueOperations);

        authService.sendSmsCode("13800000000");

        verify(valueOperations).set("mate:sms:phone-hash", "123456", 5, TimeUnit.MINUTES);
    }

    @Test
    void refreshTokenRejectsBannedUser() {
        OAuth2AccessTokenDO token = new OAuth2AccessTokenDO();
        token.setUserId(7L);
        when(oauth2TokenService.refreshAccessToken("refresh-token", "default")).thenReturn(token);
        when(sysUserMapper.selectById(7L)).thenReturn(SysUserDO.builder().userId(7L).status(2).build());

        ServiceException ex = assertThrows(ServiceException.class,
                () -> authService.refreshToken("refresh-token"));

        assertEquals(RESOURCE_OWNER_MISMATCH.getCode(), ex.getCode());
    }

    @Test
    void refreshTokenAllowsActiveUser() {
        OAuth2AccessTokenDO token = new OAuth2AccessTokenDO();
        token.setUserId(7L);
        when(oauth2TokenService.refreshAccessToken("refresh-token", "default")).thenReturn(token);
        when(sysUserMapper.selectById(7L)).thenReturn(SysUserDO.builder().userId(7L).status(0).build());

        assertSame(token, authService.refreshToken("refresh-token"));
    }

    @Test
    void updateProfileSetsSignature() {
        when(sysUserMapper.selectById(7L)).thenReturn(SysUserDO.builder().userId(7L).status(0).build());

        authService.updateProfile(7L, null, null, null, "一起打球");

        org.mockito.ArgumentCaptor<SysUserDO> update = org.mockito.ArgumentCaptor.forClass(SysUserDO.class);
        verify(sysUserMapper).updateById(update.capture());
        assertEquals("一起打球", update.getValue().getSignature());
    }

    @Test
    void updateProfileRejectsTooLongSignature() {
        ServiceException ex = assertThrows(ServiceException.class,
                () -> authService.updateProfile(7L, null, null, null, "x".repeat(101)));

        assertEquals(cn.iocoder.yudao.module.mate.enums.ErrorCodeConstants.PARAM_INVALID.getCode(), ex.getCode());
        verify(sysUserMapper, org.mockito.Mockito.never()).updateById(org.mockito.ArgumentMatchers.any(SysUserDO.class));
    }

    @Test
    void listActiveBenefitsFiltersExpired() {
        java.time.LocalDateTime now = java.time.LocalDateTime.now();
        cn.iocoder.yudao.module.mate.dal.dataobject.trade.MemberBenefitDO permanent =
                cn.iocoder.yudao.module.mate.dal.dataobject.trade.MemberBenefitDO.builder()
                        .benefitKey("publish_daily_limit").benefitValue("10").build();
        cn.iocoder.yudao.module.mate.dal.dataobject.trade.MemberBenefitDO future =
                cn.iocoder.yudao.module.mate.dal.dataobject.trade.MemberBenefitDO.builder()
                        .benefitKey("super_expose").benefitValue("1").expireAt(now.plusDays(1)).build();
        cn.iocoder.yudao.module.mate.dal.dataobject.trade.MemberBenefitDO expired =
                cn.iocoder.yudao.module.mate.dal.dataobject.trade.MemberBenefitDO.builder()
                        .benefitKey("top_card").benefitValue("1").expireAt(now.minusDays(1)).build();
        when(memberBenefitMapper.selectListActive(7L)).thenReturn(java.util.List.of(permanent, future, expired));

        java.util.List<AuthService.BenefitItem> benefits = authService.listActiveBenefits(7L);

        assertEquals(2, benefits.size());
        assertEquals("publish_daily_limit", benefits.get(0).benefitKey());
        assertEquals("10", benefits.get(0).benefitValue());
    }

    @Mock
    private cn.iocoder.yudao.module.mate.dal.mysql.trade.MemberBenefitMapper memberBenefitMapper;

    @Test
    void verificationProgressRejectsAnotherUsersRecord() {
        AuthRecordDO record = AuthRecordDO.builder().recordId(10L).userId(8L).build();
        when(authRecordMapper.selectById(10L)).thenReturn(record);

        ServiceException ex = assertThrows(ServiceException.class,
                () -> authService.getAuthRecord(7L, 10L));

        assertEquals(RESOURCE_OWNER_MISMATCH.getCode(), ex.getCode());
    }

    @Test
    void verificationProgressReturnsOwnRecord() {
        AuthRecordDO record = AuthRecordDO.builder().recordId(10L).userId(7L).build();
        when(authRecordMapper.selectById(10L)).thenReturn(record);

        assertSame(record, authService.getAuthRecord(7L, 10L));
    }

    @Test
    void verificationProgressRejectsMissingRecord() {
        ServiceException ex = assertThrows(ServiceException.class,
                () -> authService.getAuthRecord(7L, 10L));

        assertEquals(AUTH_RECORD_NOT_EXISTS.getCode(), ex.getCode());
    }
}
