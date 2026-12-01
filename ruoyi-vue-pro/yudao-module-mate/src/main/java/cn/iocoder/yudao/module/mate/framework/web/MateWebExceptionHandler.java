package cn.iocoder.yudao.module.mate.framework.web;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * 乙侧接口的参数异常兜底。
 *
 * <p>只作用于 mate 模块自己的 controller（basePackages 限定），不影响框架与其他模块。</p>
 *
 * <p>为什么要这一层：资金类接口（转账 / 充值 / 下单 / 挂售）都强制要求 {@code Idempotency-Key}，
 * 而 Spring 对"必填请求头缺失"抛出的 {@link MissingRequestHeaderException} 不属于业务异常，
 * 会一路落到 GlobalExceptionHandler 的兜底分支变成 500「系统异常」。
 * 明明是客户端少传了一个头，却报成服务端挂了，排查成本很高，语义也不对。
 * 这里统一翻成 400 + 明确文案，前端能直接提示，日志也不用再当故障查。</p>
 */
@Slf4j
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(basePackages = "cn.iocoder.yudao.module.mate.controller")
public class MateWebExceptionHandler {

    @ExceptionHandler(MissingRequestHeaderException.class)
    public CommonResult<Object> handleMissingHeader(MissingRequestHeaderException ex) {
        log.warn("[handleMissingHeader][缺少必填请求头({})]", ex.getHeaderName());
        return CommonResult.error(400, "缺少必填请求头：" + ex.getHeaderName());
    }
}
