package cn.iocoder.yudao.module.mate.framework.idempotent;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 接口级幂等：读取 Idempotency-Key，命中时重放首次成功结果。
 *
 * <p>与芋道默认 @Idempotent 不同，本注解面向 /api/v1 契约：Key 来自请求头，
 * 同 Key 同参数返回首次结果，同 Key 不同参数拒绝，不同 Key 互不影响。</p>
 */
@Documented
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface ApiIdempotent {

    /** 成功结果缓存时间，单位秒 */
    int timeout() default 600;
}
