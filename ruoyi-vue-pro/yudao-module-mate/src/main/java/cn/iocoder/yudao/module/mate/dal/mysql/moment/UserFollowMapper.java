package cn.iocoder.yudao.module.mate.dal.mysql.moment;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.mate.dal.dataobject.moment.UserFollowDO;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * M5 关注 Mapper。uk_follower_followee 唯一键防重，取关走物理 DELETE
 * （否则"取关后再关注"会撞唯一键）。
 */
@Mapper
public interface UserFollowMapper extends BaseMapperX<UserFollowDO> {

    default UserFollowDO selectByFollowerAndFollowee(Long followerId, Long followeeId) {
        return selectOne(new LambdaQueryWrapperX<UserFollowDO>()
                .eq(UserFollowDO::getFollowerId, followerId)
                .eq(UserFollowDO::getFolloweeId, followeeId));
    }

    @Delete("DELETE FROM user_follow WHERE follower_id = #{followerId} AND followee_id = #{followeeId}")
    int deleteByFollowerAndFollowee(@Param("followerId") Long followerId, @Param("followeeId") Long followeeId);

    /** 我关注了谁（按关注时间倒序，最近关注的在前） */
    default List<Long> selectFolloweeIds(Long followerId) {
        return selectList(new LambdaQueryWrapperX<UserFollowDO>()
                .eq(UserFollowDO::getFollowerId, followerId)
                .orderByDesc(UserFollowDO::getId))
                .stream().map(UserFollowDO::getFolloweeId).toList();
    }

    /** 谁关注了我 */
    default List<Long> selectFollowerIds(Long followeeId) {
        return selectList(new LambdaQueryWrapperX<UserFollowDO>()
                .eq(UserFollowDO::getFolloweeId, followeeId)
                .orderByDesc(UserFollowDO::getId))
                .stream().map(UserFollowDO::getFollowerId).toList();
    }

    default Long countFollowing(Long followerId) {
        return selectCount(new LambdaQueryWrapperX<UserFollowDO>()
                .eq(UserFollowDO::getFollowerId, followerId));
    }

    default Long countFollowers(Long followeeId) {
        return selectCount(new LambdaQueryWrapperX<UserFollowDO>()
                .eq(UserFollowDO::getFolloweeId, followeeId));
    }
}
