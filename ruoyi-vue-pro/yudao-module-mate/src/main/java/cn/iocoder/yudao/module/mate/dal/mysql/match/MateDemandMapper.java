package cn.iocoder.yudao.module.mate.dal.mysql.match;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.mate.dal.dataobject.match.MateDemandDO;
import cn.iocoder.yudao.module.mate.enums.DemandStatusEnum;
import org.apache.ibatis.annotations.Mapper;

import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface MateDemandMapper extends BaseMapperX<MateDemandDO> {

    default PageResult<MateDemandDO> selectPage(PageParam pageParam, String cityCode, String activityType, Integer status) {
        return selectPage(pageParam, new LambdaQueryWrapperX<MateDemandDO>()
                .eqIfPresent(MateDemandDO::getCityCode, cityCode)
                .eqIfPresent(MateDemandDO::getActivityType, activityType)
                .eqIfPresent(MateDemandDO::getStatus, status)
                .orderByDesc(MateDemandDO::getDemandId));
    }

    /**
     * 游标分页 + 排序。游标必须与排序字段一致，否则翻页会重复/漏项：
     * - latest：只按 demand_id 倒序，游标就是 demandId；
     * - hot：按 joined_count 倒序，游标是「已报名人数 + demandId」；
     * - soon：按 start_time 升序，游标是「开始时间秒 + demandId」。
     */
    default List<MateDemandDO> selectCursorList(String sort, Integer hotValue, LocalDateTime soonValue,
                                                Long beforeId, int size, String cityCode,
                                                String activityType, Integer status) {
        return selectCursorList(sort, hotValue, soonValue, beforeId, size, cityCode, activityType,
                status == null ? null : List.of(status));
    }

    /**
     * 同上，但状态支持多值：广场默认要一次拿到「招募中/已成团/进行中/已结束」几种公开状态。
     */
    default List<MateDemandDO> selectCursorList(String sort, Integer hotValue, LocalDateTime soonValue,
                                                Long beforeId, int size, String cityCode,
                                                String activityType, java.util.Collection<Integer> statuses) {
        LambdaQueryWrapperX<MateDemandDO> wrapper = new LambdaQueryWrapperX<MateDemandDO>()
                .eqIfPresent(MateDemandDO::getCityCode, cityCode)
                .eqIfPresent(MateDemandDO::getActivityType, activityType)
                .inIfPresent(MateDemandDO::getStatus, statuses);
        if ("hot".equals(sort)) {
            if (hotValue != null) {
                wrapper.and(w -> w.lt(MateDemandDO::getJoinedCount, hotValue)
                        .or(q -> q.eq(MateDemandDO::getJoinedCount, hotValue).lt(MateDemandDO::getDemandId, beforeId)));
            }
            wrapper.orderByDesc(MateDemandDO::getJoinedCount).orderByDesc(MateDemandDO::getDemandId);
        } else if ("soon".equals(sort)) {
            if (soonValue != null) {
                wrapper.and(w -> w.gt(MateDemandDO::getStartTime, soonValue)
                        .or(q -> q.eq(MateDemandDO::getStartTime, soonValue).lt(MateDemandDO::getDemandId, beforeId)));
            }
            wrapper.orderByAsc(MateDemandDO::getStartTime).orderByDesc(MateDemandDO::getDemandId);
        } else {
            wrapper.ltIfPresent(MateDemandDO::getDemandId, beforeId);
            wrapper.orderByDesc(MateDemandDO::getDemandId);
        }
        return selectListLimitN(wrapper, size + 1);
    }

    /** 提醒候选：招募中、还没提醒过、开始时间已进入提醒窗口（提前 6 小时） */
    default List<MateDemandDO> selectRemindCandidates(LocalDateTime deadline, int limit) {
        return selectListLimitN(new LambdaQueryWrapperX<MateDemandDO>()
                .eq(MateDemandDO::getStatus, DemandStatusEnum.RECRUITING.getStatus())
                .eq(MateDemandDO::getRemindFlag, 0)
                .le(MateDemandDO::getStartTime, deadline)
                .orderByAsc(MateDemandDO::getStartTime), limit);
    }

    /** 已过开始时间但仍在招募中：定时任务按"没人拼满"关闭 */
    default List<MateDemandDO> selectExpiredRecruiting(LocalDateTime now, int limit) {
        return selectListLimitN(new LambdaQueryWrapperX<MateDemandDO>()
                .eq(MateDemandDO::getStatus, DemandStatusEnum.RECRUITING.getStatus())
                .lt(MateDemandDO::getStartTime, now)
                .orderByAsc(MateDemandDO::getStartTime), limit);
    }

    /** 我的需求：发起人视角，含全部状态 */
    default List<MateDemandDO> selectMine(Long publisherId, Long beforeId, int limit) {
        return selectListLimitN(new LambdaQueryWrapperX<MateDemandDO>()
                .eq(MateDemandDO::getPublisherId, publisherId)
                .ltIfPresent(MateDemandDO::getDemandId, beforeId)
                .orderByDesc(MateDemandDO::getDemandId), limit);
    }
}
