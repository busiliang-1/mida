package cn.iocoder.yudao.module.mate.dal.mysql.match;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.mate.dal.dataobject.match.MateMatchDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface MateMatchMapper extends BaseMapperX<MateMatchDO> {

    default MateMatchDO selectByLowHigh(Long lowId, Long highId) {
        return selectOne(new LambdaQueryWrapperX<MateMatchDO>()
                .eq(MateMatchDO::getUserLowId, lowId)
                .eq(MateMatchDO::getUserHighId, highId));
    }

    /** 我的搭子：任一列等于我，按 match_id 倒序做游标（雪花 ID 单调递增） */
    default List<MateMatchDO> selectByUser(Long userId, Long beforeId, int limit) {
        return selectListLimitN(new LambdaQueryWrapperX<MateMatchDO>()
                .and(true, w -> w.eq(MateMatchDO::getUserLowId, userId)
                        .or().eq(MateMatchDO::getUserHighId, userId))
                .lt(beforeId != null, MateMatchDO::getMatchId, beforeId)
                .orderByDesc(MateMatchDO::getMatchId), limit);
    }
}
