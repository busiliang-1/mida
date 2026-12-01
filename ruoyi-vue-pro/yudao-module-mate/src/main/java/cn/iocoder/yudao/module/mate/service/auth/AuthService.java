package cn.iocoder.yudao.module.mate.service.auth;

import cn.iocoder.yudao.module.mate.dal.dataobject.auth.AuthRecordDO;
import cn.iocoder.yudao.module.mate.dal.dataobject.auth.SysUserDO;
import cn.iocoder.yudao.module.system.dal.dataobject.oauth2.OAuth2AccessTokenDO;
import jakarta.validation.constraints.NotBlank;

/**
 * M1 用户与认证 Service。
 */
public interface AuthService {

    /** 发送短信验证码（替身：固定 123456，存 Redis） */
    void sendSmsCode(String phone);

    /** 手机号注册，建立 L1，返回用户 ID */
    Long register(String phone, String code, String nickname);

    /** 手机号登录，签发 C 端令牌 */
    OAuth2AccessTokenDO login(String phone, String code);

    /** 发送 QQ 邮箱验证码（真实 SMTP） */
    void sendEmailCode(String email);

    /** QQ 邮箱登录：仅允许已绑定手机号账号的邮箱 */
    OAuth2AccessTokenDO loginByEmail(String email, String code);

    /** QQ 邮箱首次登录：同时校验邮箱验证码和手机号验证码，绑定后签发令牌 */
    OAuth2AccessTokenDO bindEmailAndLogin(String email, String emailCode, String phone, String smsCode);

    /** 提交认证：authType=1 实名(L2,替身自动通过) / 2 学校(L3,转人工) */
    Long submitVerification(Long userId, Integer authType, String materialDigest,
                            String reportNo, String realName, String idCard);

    /** 后台审核认证记录：action=1 通过 / 2 驳回 */
    void reviewAuthRecord(Long recordId, Integer action, String operator, Integer schoolId);

    /** 查用户 */
    SysUserDO getUser(Long userId);

    /** 更新本人资料：昵称、头像 */
    void updateProfile(Long userId, String nickname, String avatarUrl);

    /** 查认证等级（供切面/其他模块） */
    Integer getAuthLevel(Long userId);

    /** 查认证记录 */
    AuthRecordDO getAuthRecord(Long recordId);
}
