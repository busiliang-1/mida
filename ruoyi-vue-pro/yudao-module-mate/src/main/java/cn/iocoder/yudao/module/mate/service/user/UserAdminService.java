package cn.iocoder.yudao.module.mate.service.user;

import cn.iocoder.yudao.module.mate.framework.web.CursorPage;

/**
 * 后台 C 端用户管理（#73/#74）。列表脱敏：不暴露手机号密文/HMAC。
 */
public interface UserAdminService {

    CursorPage<UserItem> cursorPage(String cursor, int size, Integer status);

    /** status 0正常1限制2封禁；封禁立即失效该用户全部 MEMBER 令牌 */
    void updateStatus(Long userId, Integer status);

    record UserItem(Long userId, String nickname, Integer authLevel, Integer schoolId,
                    Integer creditScore, Integer gender, Integer status, java.time.LocalDateTime createTime) {
    }
}
