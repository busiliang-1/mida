package cn.iocoder.yudao.module.mate.service.auth;

import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.mate.dal.dataobject.auth.SysUserDO;
import cn.iocoder.yudao.module.mate.dal.mysql.auth.AuthRecordMapper;
import cn.iocoder.yudao.module.mate.dal.mysql.auth.SysUserMapper;
import cn.iocoder.yudao.module.mate.framework.crypto.PhoneCryptoService;
import cn.iocoder.yudao.module.system.service.oauth2.OAuth2TokenService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * M1 密码体系单测：
 * 登录密码 6-20 位且不能纯数字；支付密码固定 6 位数字；
 * 未设置支付密码时付款必须 5002，密码不匹配必须 5003，旧密码不对不能改。
 */
@ExtendWith(MockitoExtension.class)
class AuthServiceImplPasswordTest {

    private static final Long USER_ID = 3001L;
    private static final String LOGIN_PEPPER = "mida-login-v1";
    private static final String PAY_PEPPER = "mida-pay-v1";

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

    @InjectMocks
    private AuthServiceImpl authService;

    private SysUserDO user(String loginPassword, String payPassword) {
        return SysUserDO.builder().userId(USER_ID).nickname("小觅").authLevel(3)
                .password(loginPassword).payPassword(payPassword).build();
    }

    private String loginHash(String raw) {
        return DigestUtil.sha256Hex(USER_ID + ":" + raw + ":" + LOGIN_PEPPER);
    }

    private String payHash(String raw) {
        return DigestUtil.sha256Hex(USER_ID + ":" + raw + ":" + PAY_PEPPER);
    }

    @Test
    void setLoginPasswordRejectsPureDigits() {
        when(sysUserMapper.selectById(USER_ID)).thenReturn(user(null, null));

        ServiceException ex = assertThrows(ServiceException.class,
                () -> authService.setPassword(USER_ID, null, "12345678"));

        assertEquals(1001, ex.getCode());
        verify(sysUserMapper, never()).updateById(any(SysUserDO.class));
    }

    @Test
    void setLoginPasswordRejectsTooShort() {
        when(sysUserMapper.selectById(USER_ID)).thenReturn(user(null, null));

        ServiceException ex = assertThrows(ServiceException.class,
                () -> authService.setPassword(USER_ID, null, "ab12"));

        assertEquals(1001, ex.getCode());
    }

    @Test
    void setLoginPasswordFirstTimeNeedsNoOldPassword() {
        when(sysUserMapper.selectById(USER_ID)).thenReturn(user(null, null));

        authService.setPassword(USER_ID, null, "mida2026");

        verify(sysUserMapper).updateById(any(SysUserDO.class));
    }

    @Test
    void changingLoginPasswordRequiresCorrectOldPassword() {
        when(sysUserMapper.selectById(USER_ID)).thenReturn(user(loginHash("mida2026"), null));

        ServiceException ex = assertThrows(ServiceException.class,
                () -> authService.setPassword(USER_ID, "wrong-old", "mida2027"));

        assertEquals(1001009, ex.getCode());
        verify(sysUserMapper, never()).updateById(any(SysUserDO.class));
    }

    @Test
    void setPayPasswordMustBeSixDigits() {
        when(sysUserMapper.selectById(USER_ID)).thenReturn(user(null, null));

        ServiceException ex = assertThrows(ServiceException.class,
                () -> authService.setPayPassword(USER_ID, null, "12ab56"));

        assertEquals(1001, ex.getCode());
    }

    @Test
    void verifyPayPasswordFailsWhenNotSet() {
        when(sysUserMapper.selectById(USER_ID)).thenReturn(user(null, null));

        ServiceException ex = assertThrows(ServiceException.class,
                () -> authService.verifyPayPassword(USER_ID, "123456"));

        // 5002 让前端知道要引导用户去设置，而不是提示"密码错误"
        assertEquals(5002, ex.getCode());
    }

    @Test
    void verifyPayPasswordFailsOnMismatch() {
        when(sysUserMapper.selectById(USER_ID)).thenReturn(user(null, payHash("123456")));

        ServiceException ex = assertThrows(ServiceException.class,
                () -> authService.verifyPayPassword(USER_ID, "654321"));

        assertEquals(5003, ex.getCode());
    }

    @Test
    void verifyPayPasswordPassesOnMatch() {
        when(sysUserMapper.selectById(USER_ID)).thenReturn(user(null, payHash("123456")));

        // 不抛异常即为通过
        authService.verifyPayPassword(USER_ID, "123456");
    }

    @Test
    void cannotReuseSamePayPassword() {
        when(sysUserMapper.selectById(USER_ID)).thenReturn(user(null, payHash("123456")));

        ServiceException ex = assertThrows(ServiceException.class,
                () -> authService.setPayPassword(USER_ID, "123456", "123456"));

        assertEquals(1001, ex.getCode());
    }
}
