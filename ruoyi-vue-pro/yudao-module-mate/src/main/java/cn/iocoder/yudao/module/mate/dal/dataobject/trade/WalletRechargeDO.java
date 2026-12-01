package cn.iocoder.yudao.module.mate.dal.dataobject.trade;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * M4 钱包充值单 DO。
 * 充值走"先建单再支付"：建单不改变余额，支付成功才入账，
 * 这样支付密码校验失败或用户取消都不会影响钱包，避免出现"钱没付余额却变了"。
 */
@TableName("wallet_recharge")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WalletRechargeDO extends BaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long rechargeId;
    private String rechargeNo;
    private Long userId;
    private BigDecimal amount;
    /** 0待支付 1已到账 2已取消 */
    private Integer status;
    private String payNo;
    private LocalDateTime paidAt;
}
