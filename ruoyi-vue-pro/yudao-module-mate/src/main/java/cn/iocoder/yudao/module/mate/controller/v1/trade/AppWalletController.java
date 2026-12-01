package cn.iocoder.yudao.module.mate.controller.v1.trade;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.mate.framework.auth.RequireAuthLevel;
import cn.iocoder.yudao.module.mate.service.trade.PaymentService;
import cn.iocoder.yudao.module.mate.service.trade.WalletService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

/**
 * M4 钱包接口 #39：余额 / 冻结 / 当日额度余量。
 */
@Tag(name = "用户端 - 钱包")
@RestController
@RequestMapping("/api/v1/wallet")
@Validated
public class AppWalletController {

    @Resource
    private WalletService walletService;
    @Resource
    private PaymentService paymentService;

    public record WalletRespVO(BigDecimal available, BigDecimal frozen, BigDecimal remainQuota) {
    }

    @GetMapping
    @Operation(summary = "我的钱包")
    @RequireAuthLevel(2)
    public CommonResult<WalletRespVO> getWallet() {
        WalletService.WalletView view = walletService.getWallet(getLoginUserId());
        return success(new WalletRespVO(view.available(), view.frozen(), view.remainQuota()));
    }

    public record RechargeReqVO(@NotNull @DecimalMin("0.01") BigDecimal amount,
                                @NotBlank String payPassword) {
    }

    public record RechargeRespVO(String rechargeNo, BigDecimal amount, BigDecimal available, String payNo) {
    }

    @PostMapping("/recharges")
    @Operation(summary = "钱包充值（校验支付密码，立即到账并写资金流水与支付记录）")
    @RequireAuthLevel(2)
    public CommonResult<RechargeRespVO> recharge(@RequestHeader("Idempotency-Key") String idempotencyKey,
                                                 @Valid @RequestBody RechargeReqVO reqVO) {
        PaymentService.RechargeResult r = paymentService.recharge(
                getLoginUserId(), reqVO.amount(), reqVO.payPassword(), idempotencyKey);
        return success(new RechargeRespVO(r.rechargeNo(), r.amount(), r.available(), r.payNo()));
    }
}
