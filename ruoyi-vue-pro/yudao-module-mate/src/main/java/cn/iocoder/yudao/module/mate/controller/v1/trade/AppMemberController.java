package cn.iocoder.yudao.module.mate.controller.v1.trade;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.mate.enums.trade.MemberPackageEnum;
import cn.iocoder.yudao.module.mate.framework.auth.RequireAuthLevel;
import cn.iocoder.yudao.module.mate.framework.web.CursorResult;
import cn.iocoder.yudao.module.mate.service.auth.AuthService;
import cn.iocoder.yudao.module.mate.service.trade.MemberOrderService;
import cn.iocoder.yudao.module.mate.service.trade.PaymentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;
import static cn.iocoder.yudao.module.mate.enums.ErrorCodeConstants.PARAM_INVALID;

/**
 * M4 会员接口 #43 / #44 / #45，另加前端会员中心用的 /membership 视图聚合接口。
 */
@Tag(name = "用户端 - 会员")
@RestController
@Validated
public class AppMemberController {

    @Resource
    private MemberOrderService memberOrderService;
    @Resource
    private PaymentService paymentService;
    @Resource
    private AuthService authService;

    public record PackageVO(Integer packageId, String planId, String name, Integer months, Integer days,
                            BigDecimal price, String unit, Map<String, String> benefits) {
    }

    public record CreateMemberOrderReqVO(@NotNull Integer packageId, @NotNull Integer durationMonth) {
    }

    /** 会员中心下单：planId 为字符串套餐标识，可选带支付密码直接扣款 */
    public record CreateMembershipOrderReqVO(@NotNull String planId, String payPassword) {
    }

    public record ValueAddedReqVO(@NotNull Integer type, String targetId) {
    }

    public record OrderRespVO(String orderNo, BigDecimal amount, Integer status, String payUrl,
                              LocalDateTime payDeadline) {
    }

    public record MembershipVO(Integer status, String planId, String planName, LocalDateTime expireAt,
                               Boolean hasPayPassword, List<PackageVO> packages) {
    }

    public record MemberOrderVO(String orderNo, Integer packageId, String planId, String planName,
                                BigDecimal amount, Integer status, LocalDateTime payDeadline,
                                LocalDateTime paidAt, LocalDateTime createTime) {
    }

    @GetMapping("/api/v1/member-packages")
    @Operation(summary = "会员套餐与权益列表")
    @RequireAuthLevel(1)
    public CommonResult<List<PackageVO>> listPackages() {
        return success(toPackageVOs());
    }

    @GetMapping("/api/v1/membership")
    @Operation(summary = "会员中心：我的会员状态 + 套餐")
    @RequireAuthLevel(1)
    public CommonResult<MembershipVO> myMembership() {
        Long userId = getLoginUserId();
        MemberOrderService.MemberStatus status = memberOrderService.getMyMembership(userId);
        return success(new MembershipVO(status.status(), status.planId(), status.planName(), status.expireAt(),
                authService.hasPayPassword(userId), toPackageVOs()));
    }

    @GetMapping("/api/v1/membership/orders")
    @Operation(summary = "我的会员订单（游标）")
    @RequireAuthLevel(1)
    public CommonResult<CursorResult<MemberOrderVO>> myMemberOrders(
            @RequestParam(required = false) String cursor,
            @RequestParam(required = false, defaultValue = "10") Integer size) {
        List<MemberOrderService.OrderItem> items = memberOrderService.listMyOrders(getLoginUserId(), cursor, size);
        List<MemberOrderVO> list = items.stream()
                .map(o -> new MemberOrderVO(o.orderNo(), o.packageId(), planId(o.packageId()), o.planName(),
                        o.amount(), o.status(), o.payDeadline(), o.paidAt(), o.createTime()))
                .toList();
        // 游标用 order_id（雪花递增），比 order_no 稳定
        boolean hasMore = items.size() >= Math.max(size, 1);
        String nextCursor = hasMore ? String.valueOf(items.get(items.size() - 1).orderId()) : null;
        return success(new CursorResult<>(list, nextCursor, hasMore));
    }

    @PostMapping("/api/v1/membership/orders")
    @Operation(summary = "会员中心下单（可选带支付密码立即生效）")
    @RequireAuthLevel(1)
    public CommonResult<OrderRespVO> createMembershipOrder(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody CreateMembershipOrderReqVO reqVO) {
        Integer packageId = packageIdOf(reqVO.planId());
        String key = idempotencyKey == null ? "membership-" + reqVO.planId() : idempotencyKey;
        MemberOrderService.CreateOrderResult result = memberOrderService.createMemberOrder(
                getLoginUserId(), packageId, monthsOf(packageId), key);
        // 没带支付密码 → 只建单，前端弹支付密码框后走 /payments；
        // 带了 → 直接扣款，返回 status=2 已生效
        if (reqVO.payPassword() == null || reqVO.payPassword().isBlank()) {
            return success(toOrderResp(result));
        }
        PaymentService.PayResult paid = paymentService.pay(getLoginUserId(), result.orderNo(), reqVO.payPassword());
        return success(new OrderRespVO(result.orderNo(), result.amount(), paid.orderStatus(),
                result.payUrl(), result.payDeadline()));
    }

    @PostMapping("/api/v1/member-orders")
    @Operation(summary = "创建会员订单（按 packageId，返回收银台链接）")
    @RequireAuthLevel(1)
    public CommonResult<OrderRespVO> createMemberOrder(@RequestHeader("Idempotency-Key") String idempotencyKey,
                                                       @Valid @RequestBody CreateMemberOrderReqVO reqVO) {
        MemberOrderService.CreateOrderResult result = memberOrderService.createMemberOrder(
                getLoginUserId(), reqVO.packageId(), reqVO.durationMonth(), idempotencyKey);
        return success(toOrderResp(result));
    }

    @PostMapping("/api/v1/value-added-orders")
    @Operation(summary = "增值服务订单（置顶/曝光）")
    @RequireAuthLevel(2)
    public CommonResult<OrderRespVO> createValueAddedOrder(@RequestHeader("Idempotency-Key") String idempotencyKey,
                                                           @Valid @RequestBody ValueAddedReqVO reqVO) {
        MemberOrderService.CreateOrderResult result = memberOrderService.createValueAddedOrder(
                getLoginUserId(), reqVO.type(), reqVO.targetId(), idempotencyKey);
        return success(toOrderResp(result));
    }

    private OrderRespVO toOrderResp(MemberOrderService.CreateOrderResult result) {
        return new OrderRespVO(result.orderNo(), result.amount(), result.status(), result.payUrl(),
                result.payDeadline());
    }

    private List<PackageVO> toPackageVOs() {
        return Arrays.stream(MemberPackageEnum.values())
                .map(p -> new PackageVO(p.getPackageId(), planId(p.getPackageId()), p.getName(), p.getMonths(),
                        p.getMonths() * 30, p.getPrice(),
                        String.format("约 %.2f 元/天", p.getPrice().doubleValue() / (p.getMonths() * 30)),
                        p.getBenefits()))
                .toList();
    }

    private Integer packageIdOf(String planId) {
        return switch (String.valueOf(planId).toLowerCase()) {
            case "monthly", "1" -> 1;
            case "quarterly", "2" -> 2;
            case "annual", "3" -> 3;
            default -> throw exception(PARAM_INVALID);
        };
    }

    private Integer monthsOf(Integer packageId) {
        MemberPackageEnum pkg = MemberPackageEnum.of(packageId);
        return pkg == null ? 1 : pkg.getMonths();
    }

    private String planId(Integer packageId) {
        MemberPackageEnum pkg = MemberPackageEnum.of(packageId);
        if (pkg == null) {
            return null;
        }
        return switch (pkg) {
            case BASIC -> "monthly";
            case PRO -> "quarterly";
            case YEAR -> "annual";
        };
    }
}
