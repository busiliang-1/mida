package cn.iocoder.yudao.module.mate.service.user;

import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.module.mate.dal.dataobject.auth.SysUserDO;
import cn.iocoder.yudao.module.mate.dal.mysql.auth.SysUserMapper;
import cn.iocoder.yudao.module.mate.framework.web.CursorPage;
import cn.iocoder.yudao.module.system.service.oauth2.OAuth2TokenService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.mate.enums.ErrorCodeConstants.AUTH_USER_NOT_EXISTS;
import static cn.iocoder.yudao.module.mate.enums.ErrorCodeConstants.PARAM_INVALID;

@Service
public class UserAdminServiceImpl implements UserAdminService {

    private static final int MAX_PAGE_SIZE = 50;

    @Resource
    private SysUserMapper sysUserMapper;
    @Resource
    private OAuth2TokenService oauth2TokenService;

    @Override
    public CursorPage<UserItem> cursorPage(String cursor, int size, Integer status) {
        if (size <= 0) {
            throw exception(PARAM_INVALID);
        }
        int pageSize = Math.min(size, MAX_PAGE_SIZE);
        Long beforeId = null;
        if (cursor != null && !cursor.isBlank()) {
            try {
                beforeId = Long.valueOf(cursor);
            } catch (NumberFormatException ex) {
                throw exception(PARAM_INVALID);
            }
            if (beforeId <= 0) {
                throw exception(PARAM_INVALID);
            }
        }
        List<SysUserDO> rows = sysUserMapper.selectCursorList(beforeId, pageSize, status);
        boolean hasMore = rows.size() > pageSize;
        if (hasMore) {
            rows = rows.subList(0, pageSize);
        }
        List<UserItem> items = rows.stream()
                .map(u -> new UserItem(u.getUserId(), u.getNickname(), u.getAuthLevel(), u.getSchoolId(),
                        u.getCreditScore(), u.getGender(), u.getStatus(), u.getCreateTime()))
                .toList();
        String nextCursor = hasMore ? String.valueOf(items.get(items.size() - 1).userId()) : null;
        return new CursorPage<>(items, nextCursor, hasMore);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateStatus(Long userId, Integer status) {
        if (status == null || status < 0 || status > 2) {
            throw exception(PARAM_INVALID);
        }
        SysUserDO user = sysUserMapper.selectById(userId);
        if (user == null) {
            throw exception(AUTH_USER_NOT_EXISTS);
        }
        if (Objects.equals(user.getStatus(), status)) {
            return; // 同状态重复设置：幂等无操作
        }
        SysUserDO update = new SysUserDO();
        update.setUserId(userId);
        update.setStatus(status);
        sysUserMapper.updateById(update);
        if (status == 2) {
            // 封禁立即失效全部 MEMBER 令牌，不等 2h 自然过期
            oauth2TokenService.removeAccessToken(userId, UserTypeEnum.MEMBER.getValue());
        }
    }
}
