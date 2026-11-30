package cn.iocoder.yudao.module.mate.framework.security;

import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.aop.aspectj.annotation.AspectJProxyFactory;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.AopTestUtils;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RequireAdminAspectTest {

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void memberTokenCannotInvokeAdminOperation() {
        setLoginUser(UserTypeEnum.MEMBER.getValue());
        AdminOperation target = proxy();

        assertThrows(ServiceException.class, target::execute);
        assertFalse(AopTestUtils.<AdminOperation>getTargetObject(target).invoked);
    }

    @Test
    void adminTokenCanInvokeAdminOperation() {
        setLoginUser(UserTypeEnum.ADMIN.getValue());
        AdminOperation target = proxy();

        target.execute();

        assertTrue(AopTestUtils.<AdminOperation>getTargetObject(target).invoked);
    }

    private AdminOperation proxy() {
        AspectJProxyFactory factory = new AspectJProxyFactory(new AdminOperation());
        factory.addAspect(new RequireAdminAspect());
        return factory.getProxy();
    }

    private void setLoginUser(Integer userType) {
        LoginUser loginUser = new LoginUser().setId(1L).setUserType(userType);
        SecurityFrameworkUtils.setLoginUser(loginUser, new MockHttpServletRequest());
    }

    @RequireAdmin
    static class AdminOperation {
        boolean invoked;

        void execute() {
            invoked = true;
        }

        boolean isInvoked() {
            return invoked;
        }
    }
}
