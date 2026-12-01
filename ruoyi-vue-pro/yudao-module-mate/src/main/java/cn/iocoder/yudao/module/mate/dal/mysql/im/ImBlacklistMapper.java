package cn.iocoder.yudao.module.mate.dal.mysql.im;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.mate.dal.dataobject.im.ImBlacklistDO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

import java.util.List;

@Mapper
public interface ImBlacklistMapper extends BaseMapperX<ImBlacklistDO> {

    default boolean existsBlock(Long userId, Long blockedUserId) {
        return selectCount(new LambdaQueryWrapperX<ImBlacklistDO>()
                .eq(ImBlacklistDO::getUserId, userId)
                .eq(ImBlacklistDO::getBlockedUserId, blockedUserId)) > 0;
    }

    /** 双向拉黑：任一方拉黑即视为阻断 */
    default boolean existsEitherDirection(Long userId, Long otherUserId) {
        return existsBlock(userId, otherUserId) || existsBlock(otherUserId, userId);
    }

    default List<ImBlacklistDO> selectListByUser(Long userId) {
        return selectList(new LambdaQueryWrapperX<ImBlacklistDO>()
                .eq(ImBlacklistDO::getUserId, userId));
    }

    /**
     * 复活一条被逻辑删除的拉黑记录。
     * 唯一键 uk_user_blocked(user_id, blocked_user_id) 不含 deleted 列，解除拉黑只是 deleted=1，
     * 再次拉黑时直接 insert 会撞唯一键 —— 那样"解除后再拉黑"就静默失效了。
     */
    @Update("UPDATE im_blacklist SET deleted = 0, update_time = NOW() "
            + "WHERE user_id = #{userId} AND blocked_user_id = #{blockedUserId} AND deleted <> 0")
    int revive(@Param("userId") Long userId, @Param("blockedUserId") Long blockedUserId);
}
