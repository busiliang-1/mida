package cn.iocoder.yudao.module.mate.dal.mysql.auth;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.mate.dal.dataobject.auth.SysUserDO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

import java.util.List;

@Mapper
public interface SysUserMapper extends BaseMapperX<SysUserDO> {

    default SysUserDO selectByPhoneHash(String phoneHash) {
        return selectOne(new LambdaQueryWrapperX<SysUserDO>()
                .eq(SysUserDO::getPhoneHash, phoneHash));
    }

    default SysUserDO selectByEmailHash(String emailHash) {
        return selectOne(new LambdaQueryWrapperX<SysUserDO>()
                .eq(SysUserDO::getEmailHash, emailHash));
    }

    /** 信用分原子加减：区间 [0,950] 在 SQL 里夹取，避免并发读写丢更新 */
    @Update("UPDATE sys_user SET credit_score = GREATEST(0, LEAST(950, credit_score + #{delta})) "
            + "WHERE user_id = #{userId} AND deleted = b'0'")
    int addCreditScore(@Param("userId") Long userId, @Param("delta") int delta);

    /** 昵称模糊搜索，按 userId 倒序做游标（新注册的排前面） */
    default List<SysUserDO> selectByNicknameLike(String keyword, Long beforeUserId, int limit) {
        return selectListLimitN(new LambdaQueryWrapperX<SysUserDO>()
                .like(SysUserDO::getNickname, keyword)
                .lt(beforeUserId != null, SysUserDO::getUserId, beforeUserId)
                .orderByDesc(SysUserDO::getUserId), limit);
    }

    /** 后台用户列表：昵称模糊 + 状态筛选，按 userId 倒序游标 */
    default List<SysUserDO> selectCursorList(String keyword, Integer status, Long beforeUserId, int limit) {
        boolean hasKeyword = keyword != null && !keyword.isBlank();
        return selectListLimitN(new LambdaQueryWrapperX<SysUserDO>()
                .like(hasKeyword, SysUserDO::getNickname, keyword)
                .eq(status != null, SysUserDO::getStatus, status)
                .lt(beforeUserId != null, SysUserDO::getUserId, beforeUserId)
                .orderByDesc(SysUserDO::getUserId), limit);
    }

    /** 一次按 id 批量取用户，避免列表页 N+1 */
    default List<SysUserDO> selectByIdList(List<Long> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return List.of();
        }
        return selectBatchIds(userIds);
    }
}
