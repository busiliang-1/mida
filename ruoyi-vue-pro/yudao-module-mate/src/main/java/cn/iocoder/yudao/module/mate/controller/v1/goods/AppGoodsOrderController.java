package cn.iocoder.yudao.module.mate.controller.v1.goods;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.mate.framework.auth.RequireAuthLevel;
import cn.iocoder.yudao.module.mate.framework.web.CursorPage;
import cn.iocoder.yudao.module.mate.framework.web.CursorResult;
import cn.iocoder.yudao.module.mate.service.goods.GoodsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.annotation.Resource;
import jakarta.validation.constraints.Size;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

/**
 * M7 二手订单接口 #69 / #70 / #71（接入支付后的完整流转）。
 * 待支付 → 支付成功 → 待交付 → 卖家发货 → 买家确认收货 → 完成；
 * 待支付可取消或 3 分钟超时自动关闭，都会把商品放回在售。
 */
@Tag(name = "用户端 - 二手订单")
@RestController
@RequestMapping("/api/v1/goods-orders")
@Validated
public class AppGoodsOrderController {

    @Resource
    private GoodsService goodsService;

    @Schema(name = "GoodsOrderConfirmRespVO")
    public record ConfirmRespVO(Integer status) {
    }

    public record CancelReqVO(@Size(max = 64) String reason) {
    }

    public record OrderVO(Long orderId, String orderNo, Long goodsId, Long buyerId, Long sellerId,
                          BigDecimal amount, Integer status, LocalDateTime payDeadline,
                          LocalDateTime paidAt, LocalDateTime createTime) {
    }

    @PatchMapping("/{id}/confirm")
    @Operation(summary = "确认完成（兼容旧线下流程：等价于买家确认收货）")
    @RequireAuthLevel(2)
    public CommonResult<ConfirmRespVO> confirm(@RequestHeader("Idempotency-Key") String idempotencyKey,
                                              @PathVariable("id") Long orderId) {
        // 老接口按 orderId 操作：换算出单号后走同一套收货逻辑，避免维护两套状态机
        GoodsService.OrderItem item = goodsService.getOrder(getLoginUserId(), orderId);
        return success(new ConfirmRespVO(goodsService.receipt(getLoginUserId(), item.orderNo())));
    }

    @PostMapping("/{no}/receipt")
    @Operation(summary = "买家确认收货（商品置已完成，发 goods.sold）")
    @RequireAuthLevel(2)
    public CommonResult<ConfirmRespVO> receipt(@RequestHeader("Idempotency-Key") String idempotencyKey,
                                               @PathVariable("no") String orderNo) {
        return success(new ConfirmRespVO(goodsService.receipt(getLoginUserId(), orderNo)));
    }

    @PostMapping("/{no}/shipping")
    @Operation(summary = "卖家发货/当面交付（仅已支付订单）")
    @RequireAuthLevel(2)
    public CommonResult<ConfirmRespVO> shipping(@RequestHeader("Idempotency-Key") String idempotencyKey,
                                                @PathVariable("no") String orderNo) {
        return success(new ConfirmRespVO(goodsService.ship(getLoginUserId(), orderNo)));
    }

    @PostMapping("/{no}/cancellation")
    @Operation(summary = "买家取消订单（仅待支付可取消，商品放回在售）")
    @RequireAuthLevel(2)
    public CommonResult<ConfirmRespVO> cancellation(@RequestHeader("Idempotency-Key") String idempotencyKey,
                                                    @PathVariable("no") String orderNo,
                                                    @RequestBody(required = false) CancelReqVO reqVO) {
        String reason = reqVO == null ? null : reqVO.reason();
        return success(new ConfirmRespVO(goodsService.cancel(getLoginUserId(), orderNo, reason)));
    }

    @GetMapping
    @Operation(summary = "我的二手订单（role=1 买入 / 2 卖出）")
    @RequireAuthLevel(2)
    public CommonResult<CursorResult<OrderVO>> myOrders(@RequestParam(required = false) Integer role,
                                                        @RequestParam(required = false) String status,
                                                        @RequestParam(required = false) String cursor,
                                                        @RequestParam(required = false, defaultValue = "20") Integer size) {
        CursorPage<GoodsService.OrderItem> page = goodsService.myOrders(getLoginUserId(), role, cursor, size);
        List<OrderVO> list = page.list().stream()
                .map(o -> new OrderVO(o.orderId(), o.orderNo(), o.goodsId(), o.buyerId(), o.sellerId(),
                        o.amount(), o.status(), o.payDeadline(), o.paidAt(), o.createTime()))
                .toList();
        return success(new CursorResult<>(list, page.nextCursor(), page.hasMore()));
    }

    @GetMapping("/{no}")
    @Operation(summary = "二手订单详情")
    @RequireAuthLevel(2)
    public CommonResult<OrderVO> get(@PathVariable("no") String orderNo) {
        GoodsService.OrderItem o = goodsService.getOrderByNo(getLoginUserId(), orderNo);
        return success(new OrderVO(o.orderId(), o.orderNo(), o.goodsId(), o.buyerId(), o.sellerId(),
                o.amount(), o.status(), o.payDeadline(), o.paidAt(), o.createTime()));
    }
}
