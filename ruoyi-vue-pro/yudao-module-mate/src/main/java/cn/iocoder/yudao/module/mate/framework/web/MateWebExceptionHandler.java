package cn.iocoder.yudao.module.mate.framework.web;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import static cn.iocoder.yudao.module.mate.enums.ErrorCodeConstants.PARAM_INVALID;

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

    /**
     * 请求体 @Valid 校验失败统一翻成契约里的 1001。
     *
     * <p>底座 GlobalExceptionHandler 对 {@link MethodArgumentNotValidException} 返回 400，
     * 但 contract/error-codes.md 规定参数校验失败是 1001，前端错误码表也只认 1001（没有 400 条目），
     * 结果 400 落到前端兜底分支、提示语不可控。B-12（举报 reason 越界）就是靠这条对齐验收标准。</p>
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public CommonResult<Object> handleInvalidArgument(MethodArgumentNotValidException ex) {
        String detail = ex.getBindingResult().getFieldErrors().stream()
                .map(fieldError -> fieldError.getField() + " " + fieldError.getDefaultMessage())
                .findFirst()
                .orElse("参数不合法");
        log.warn("[handleInvalidArgument][{}]", detail);
        return CommonResult.error(PARAM_INVALID.getCode(), "参数校验失败：" + detail);
    }

    /** 路径变量 / 查询参数上的约束（@Min/@Max/@NotNull 等）校验失败，同样翻成 1001 */
    @ExceptionHandler(ConstraintViolationException.class)
    public CommonResult<Object> handleConstraintViolation(ConstraintViolationException ex) {
        log.warn("[handleConstraintViolation][{}]", ex.getMessage());
        return CommonResult.error(PARAM_INVALID.getCode(), "参数校验失败");
    }
}
