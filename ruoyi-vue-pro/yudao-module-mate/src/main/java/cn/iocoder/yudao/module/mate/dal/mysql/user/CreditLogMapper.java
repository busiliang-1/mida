package cn.iocoder.yudao.module.mate.dal.mysql.user;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.mate.dal.dataobject.user.CreditLogDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface CreditLogMapper extends BaseMapperX<CreditLogDO> {

    /** 我的信用分变动，按 id 倒序游标（最近的在前） */
    default List<CreditLogDO> selectByUser(Long userId, Long beforeId, int limit) {
        return selectListLimitN(new LambdaQueryWrapperX<CreditLogDO>()
                .eq(CreditLogDO::getUserId, userId)
                .lt(beforeId != null, CreditLogDO::getId, beforeId)
                .orderByDesc(CreditLogDO::getId), limit);
    }
}
