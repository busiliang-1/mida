package cn.iocoder.yudao.module.mate.framework.security;

import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Before;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.mate.enums.ErrorCodeConstants.RESOURCE_OWNER_MISMATCH;
import static cn.iocoder.yudao.module.mate.enums.ErrorCodeConstants.UNAUTHORIZED;

/**
 * ADMIN 令牌类型校验。权限点仍由 @PreAuthorize 控制，两者缺一不可。
 */
@Aspect
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 2)
public class RequireAdminAspect {

    @Before("@annotation(cn.iocoder.yudao.module.mate.framework.security.RequireAdmin) || " +
            "@within(cn.iocoder.yudao.module.mate.framework.security.RequireAdmin)")
    public void checkAdminToken() {
        LoginUser loginUser = SecurityFrameworkUtils.getLoginUser();
        if (loginUser == null) {
            throw exception(UNAUTHORIZED);
        }
        if (!UserTypeEnum.ADMIN.getValue().equals(loginUser.getUserType())) {
            throw exception(RESOURCE_OWNER_MISMATCH);
        }
    }
}
