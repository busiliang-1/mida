package cn.iocoder.yudao.module.mate.dal.mysql.auth;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.mate.dal.dataobject.auth.AuthRecordDO;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface AuthRecordMapper extends BaseMapperX<AuthRecordDO> {

    default AuthRecordDO selectByReportNo(String reportNo) {
        return selectOne(new LambdaQueryWrapperX<AuthRecordDO>()
                .eq(AuthRecordDO::getReportNo, reportNo));
    }

    default PageResult<AuthRecordDO> selectPage(PageParam pageParam, Integer verifyResult) {
        return selectPage(pageParam, new LambdaQueryWrapperX<AuthRecordDO>()
                .eqIfPresent(AuthRecordDO::getVerifyResult, verifyResult)
                .orderByDesc(AuthRecordDO::getRecordId));
    }

    default java.util.List<AuthRecordDO> selectCursorList(Long beforeId, int size, Integer verifyResult) {
        return selectList(new LambdaQueryWrapperX<AuthRecordDO>()
                .ltIfPresent(AuthRecordDO::getRecordId, beforeId)
                .eqIfPresent(AuthRecordDO::getVerifyResult, verifyResult)
                .orderByDesc(AuthRecordDO::getRecordId)
                .last("LIMIT " + (size + 1)));
    }

    /** 我的认证记录：按用户过滤，历史永久可查（"提交认证和认证进度要一直保留"） */
    default java.util.List<AuthRecordDO> selectByUserCursor(Long userId, Long beforeId, int size) {
        return selectList(new LambdaQueryWrapperX<AuthRecordDO>()
                .eq(AuthRecordDO::getUserId, userId)
                .ltIfPresent(AuthRecordDO::getRecordId, beforeId)
                .orderByDesc(AuthRecordDO::getRecordId)
                .last("LIMIT " + (size + 1)));
    }
}
