package cn.iocoder.yudao.module.mate.framework.security;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 限定仅 ADMIN 类型令牌可访问。
 *
 * <p>/api/v1/admin/** 不使用芋道默认的 /admin-api 前缀，因此 TokenAuthenticationFilter
 * 无法从 URL 自动推断用户类型；在管理端控制器上显式声明，避免 MEMBER 令牌进入后台接口。</p>
 */
@Documented
@Target({ElementType.TYPE, ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
public @interface RequireAdmin {
}
