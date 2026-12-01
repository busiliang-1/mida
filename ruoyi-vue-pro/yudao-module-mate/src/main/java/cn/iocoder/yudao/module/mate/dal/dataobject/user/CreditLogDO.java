package cn.iocoder.yudao.module.mate.dal.dataobject.user;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;

/**
 * 信用分变动流水。分数本体在 sys_user.credit_score，这里只记"为什么变、变成多少"。
 */
@TableName("mate_credit_log")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreditLogDO extends BaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long userId;

    /** 本次变化，正加负减 */
    private Integer delta;

    /** 变化后的分数 */
    private Integer afterScore;

    /** AUTH / TRADE_DONE / PAY_FROZEN / REPORT_CONFIRMED / ORDER_TIMEOUT */
    private String bizType;

    /** 展示文案 */
    private String reason;
}
