package cn.iocoder.yudao.module.mate.dal.mysql.match;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.mate.dal.dataobject.match.MateLikeDO;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface MateLikeMapper extends BaseMapperX<MateLikeDO> {

    default MateLikeDO selectByLikerAndLikee(Long likerId, Long likeeId) {
        return selectOne(new LambdaQueryWrapperX<MateLikeDO>()
                .eq(MateLikeDO::getLikerId, likerId)
                .eq(MateLikeDO::getLikeeId, likeeId));
    }

    /** 别人对我表的态：action=1 喜欢（搭子申请），按时间倒序 */
    default java.util.List<MateLikeDO> selectByLikee(Long likeeId) {
        return selectList(new LambdaQueryWrapperX<MateLikeDO>()
                .eq(MateLikeDO::getLikeeId, likeeId)
                .eq(MateLikeDO::getAction, 1)
                .orderByDesc(MateLikeDO::getCreateTime));
    }

    /** 我发出的搭子申请：action=1 喜欢，按时间倒序 */
    default java.util.List<MateLikeDO> selectByLiker(Long likerId) {
        return selectList(new LambdaQueryWrapperX<MateLikeDO>()
                .eq(MateLikeDO::getLikerId, likerId)
                .eq(MateLikeDO::getAction, 1)
                .orderByDesc(MateLikeDO::getCreateTime));
    }
}
