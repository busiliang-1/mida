package cn.iocoder.yudao.module.mate.framework.web;

import cn.iocoder.yudao.framework.security.core.handler.AuthenticationEntryPointImpl;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.security.web.AuthenticationEntryPoint;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 未登录响应码对齐（缺陷 P1-2）：只改乙侧 C 端 /api/v1/**，后台与内部接口保持底座行为。
 */
class MateUnauthorizedResponseConfigurationTest {

    private final BeanPostProcessor adapter =
            MateUnauthorizedResponseConfiguration.mateAuthenticationEntryPointAdapter();

    @Test
    @DisplayName("乙侧 C 端接口被包一层：未登录响应改由契约 1002 输出")
    void shouldWrapFrameworkEntryPoint() {
        AuthenticationEntryPointImpl framework = new AuthenticationEntryPointImpl();

        Object wrapped = adapter.postProcessAfterInitialization(framework, "authenticationEntryPoint");

        assertTrue(wrapped instanceof AuthenticationEntryPoint);
        assertNotSame(framework, wrapped, "需要替换成模块内的响应实现");
    }

    @Test
    @DisplayName("非 AuthenticationEntryPoint 的 Bean 原样返回")
    void shouldIgnoreOtherBeans() {
        Object other = new Object();
        assertSame(other, adapter.postProcessAfterInitialization(other, "someBean"));
    }

    @Test
    @DisplayName("路径边界：/api/v1/** 命中，/api/v1/admin/** 与内部接口不命中")
    void shouldMatchOnlyClientApi() {
        assertTrue(MateUnauthorizedResponseConfiguration.isClientApi(request("/api/v1/feeds")));
        assertTrue(MateUnauthorizedResponseConfiguration.isClientApi(request("/api/v1/users/1008/card")));
        assertTrue(MateUnauthorizedResponseConfiguration.isClientApi(request("/app/api/v1/matches/nearby")));

        assertFalse(MateUnauthorizedResponseConfiguration.isClientApi(request("/api/v1/admin/risk/events")));
        assertFalse(MateUnauthorizedResponseConfiguration.isClientApi(request("/internal/v1/im/messages/check")));
        assertFalse(MateUnauthorizedResponseConfiguration.isClientApi(request("/app-api/mate/match/nearby")));
    }

    private HttpServletRequest request(String uri) {
        HttpServletRequest request = mock(HttpServletRequest.class);
        when(request.getRequestURI()).thenReturn(uri);
        return request;
    }
}
