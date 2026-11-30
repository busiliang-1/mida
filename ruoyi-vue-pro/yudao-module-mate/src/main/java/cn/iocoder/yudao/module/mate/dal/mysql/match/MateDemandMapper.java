package cn.iocoder.yudao.module.mate.dal.mysql.match;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.mate.dal.dataobject.match.MateDemandDO;
import org.apache.ibatis.annotations.Mapper;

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

    /** 游标分页：demand_id < beforeId，倒序取 size+1 条判断 hasMore */
    default List<MateDemandDO> selectCursorList(Long beforeId, int size, String cityCode, String activityType, Integer status) {
        return selectList(new LambdaQueryWrapperX<MateDemandDO>()
                .ltIfPresent(MateDemandDO::getDemandId, beforeId)
                .eqIfPresent(MateDemandDO::getCityCode, cityCode)
                .eqIfPresent(MateDemandDO::getActivityType, activityType)
                .eqIfPresent(MateDemandDO::getStatus, status)
                .orderByDesc(MateDemandDO::getDemandId)
                .last("LIMIT " + (size + 1)));
    }
}
