package cn.iocoder.yudao.module.mate.dal.dataobject.match;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@TableName("mate_demand")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MateDemandDO extends BaseDO {

    @TableId(type = IdType.ASSIGN_ID)
    private Long demandId;
    private Long publisherId;
    private String activityType;
    private String title;
    private String description;
    private LocalDateTime startTime;
    private LocalDateTime endTime;
    private String locationName;
    private BigDecimal longitude;
    private BigDecimal latitude;
    private String cityCode;
    private Integer needCount;
    private Integer joinedCount;
    private Integer genderLimit;
    private Integer authLimit;
    private Integer feeMode;
    /** 状态见 DemandStatusEnum */
    private Integer status;
    /** 0未提醒 1已提醒（到期仍没人拼 / 快到开始时间还没成团），避免定时任务重复推送 */
    private Integer remindFlag;
    /** 后台审核意见：通过可留空，驳回写原因，发布者在详情页能看到 */
    private String auditRemark;
    /** 审核完成时间 */
    private LocalDateTime auditTime;
    /** 后台展示用：发布人昵称 */
    @TableField(exist = false)
    private String publisherNickname;

    /** 详情页用：当前登录人对本需求的报名状态 0待审核 1已通过 2已拒绝；没报名为 null */
    @TableField(exist = false)
    private Integer signupStatus;

    /** 详情页用：成团后建好的群聊会话 id */
    @TableField(exist = false)
    private Long sessionId;
}
