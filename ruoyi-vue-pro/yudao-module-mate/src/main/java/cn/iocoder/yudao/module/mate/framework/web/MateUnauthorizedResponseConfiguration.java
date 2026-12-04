package cn.iocoder.yudao.module.mate.framework.web;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.util.servlet.ServletUtils;
import cn.iocoder.yudao.framework.security.core.handler.AuthenticationEntryPointImpl;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.web.AuthenticationEntryPoint;

import static cn.iocoder.yudao.module.mate.enums.ErrorCodeConstants.UNAUTHORIZED;

/**
 * 未登录响应码对齐契约（1002）。
 *
 * <p><b>为什么需要这一层：</b>底座 {@link AuthenticationEntryPointImpl} 写死了
 * {@code code=401}，而契约（contract/error-codes.md）规定未登录是 {@code 1002}。
 * 实测 {@code GET /api/v1/feeds} 不带 token 返回 HTTP 200 + {@code code=401}：
 * HTTP 状态是 200（业务错误本就该 200），但 code 不对，前端按契约只能靠兼容分支兜。</p>
 *
 * <p><b>为什么不直接改底座：</b>AGENTS.md 铁律"业务代码只进 yudao-module-mate，不改底座源码"。
 * 而底座的 {@code authenticationEntryPoint} Bean 由自动配置无条件注册且没有
 * {@code @ConditionalOnMissingBean}，Spring 的 {@code @Resource} 又会按字段名优先命中它，
 * 模块里再声明同类型 Bean（哪怕 {@code @Primary}）都拿不到注入点。
 * 因此这里用 {@link BeanPostProcessor} 在初始化后<b>包一层</b>：底座实现原样保留，
 * 只替换"写什么响应"，不改鉴权判定逻辑。</p>
 *
 * <p><b>作用范围：</b>仅乙侧 C 端 {@code /api/v1/**}（排除 {@code /api/v1/admin/**}）。
 * 后台接口继续返回 401——管理端靠它跳登录页，改了反而会坏；内部接口走
 * {@code X-Internal-Token}，本来就不走这条路径。</p>
 */
@Configuration
public class MateUnauthorizedResponseConfiguration {

    /** 乙侧 C 端接口前缀 */
    private static final String CLIENT_API_PREFIX = "/api/v1/";

    /** 后台接口前缀：保持底座 401 语义，管理端登录跳转依赖它 */
    private static final String ADMIN_API_PREFIX = "/api/v1/admin/";

    @Bean
    public static BeanPostProcessor mateAuthenticationEntryPointAdapter() {
        return new BeanPostProcessor() {

            @Override
            public Object postProcessAfterInitialization(Object bean, String beanName) {
                if (!(bean instanceof AuthenticationEntryPointImpl)) {
                    return bean;
                }
                AuthenticationEntryPoint frameworkEntryPoint = (AuthenticationEntryPoint) bean;
                return (AuthenticationEntryPoint) (request, response, authException) -> {
                    if (isClientApi(request)) {
                        // HTTP 状态保持 200：业务错误用 code 表达，监控看 code 不看状态码
                        ServletUtils.writeJSON(response, CommonResult.error(UNAUTHORIZED));
                        return;
                    }
                    frameworkEntryPoint.commence(request, response, authException);
                };
            }
        };
    }

    /** 包级可见：单测要覆盖"后台/内部路径不被改写"这条边界 */
    static boolean isClientApi(HttpServletRequest request) {
        String uri = request.getRequestURI();
        if (uri == null) {
            return false;
        }
        // 去掉 context-path 干扰，只看业务路径
        int idx = uri.indexOf(CLIENT_API_PREFIX);
        String path = idx >= 0 ? uri.substring(idx) : uri;
        return path.startsWith(CLIENT_API_PREFIX) && !path.startsWith(ADMIN_API_PREFIX);
    }
}
