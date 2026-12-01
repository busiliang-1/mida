package cn.iocoder.yudao.module.mate.dal.dataobject.trade;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * M4 支付流水 DO（用户端"支付记录"页的数据源）。
 * 与 trade_pay_notify 的分工：
 * - trade_pay_notify 记录机构回调（event_id 去重，防伪造/防重放）；
 * - trade_pay_record 记录"我方认定成功的一笔支付"（order_no 唯一，是业务侧幂等键）。
 * 两者分开的原因：回调可能多次、可能失败，而支付记录只能有一条。
 */
@TableName("trade_pay_record")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TradePayRecordDO extends BaseDO {

    /** 订单类型：与 PaymentOrderTypeEnum 对应 */
    public static final int TYPE_MEMBER = 1;
    public static final int TYPE_VALUE_ADDED = 2;
    public static final int TYPE_GOODS = 3;
    public static final int TYPE_RECHARGE = 4;

    @TableId(type = IdType.ASSIGN_ID)
    private Long payId;
    private String payNo;
    private String orderNo;
    /** 1会员 2增值 3二手 4充值 */
    private Integer orderType;
    private Long userId;
    private BigDecimal amount;
    private String channel;
    /** 1成功 0失败 */
    private Integer status;
    /** 订单标题快照，列表直接展示，不必回查各业务表 */
    private String title;
    private LocalDateTime paidAt;
}
