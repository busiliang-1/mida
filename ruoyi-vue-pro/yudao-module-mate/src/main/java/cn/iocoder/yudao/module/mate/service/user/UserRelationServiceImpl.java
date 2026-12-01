package cn.iocoder.yudao.module.mate.service.user;

import cn.hutool.core.util.NumberUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.mate.dal.dataobject.auth.SysUserDO;
import cn.iocoder.yudao.module.mate.dal.mysql.auth.SysUserMapper;
import cn.iocoder.yudao.module.mate.dal.mysql.moment.UserFollowMapper;
import cn.iocoder.yudao.module.mate.framework.web.CursorPage;
import cn.iocoder.yudao.module.mate.service.im.ImBlacklistService;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.mate.enums.ErrorCodeConstants.AUTH_USER_NOT_EXISTS;

@Service
@Validated
public class UserRelationServiceImpl implements UserRelationService {

    private static final int DEFAULT_PAGE_SIZE = 20;
    private static final int MAX_PAGE_SIZE = 50;

    @Resource
    private SysUserMapper sysUserMapper;
    @Resource
    private UserFollowMapper userFollowMapper;
    @Resource
    private ImBlacklistService imBlacklistService;

    @Override
    public CursorPage<UserBrief> search(Long selfId, String keyword, String cursor, int size) {
        String kw = StrUtil.trim(keyword);
        if (StrUtil.isBlank(kw)) {
            return CursorPage.empty();
        }
        int pageSize = normalizeSize(size);
        List<SysUserDO> users;
        if (NumberUtil.isLong(kw)) {
            // 用户 ID 是 19 位雪花号：纯数字先按 ID 精确命中，命中不了再当昵称搜
            SysUserDO byId = sysUserMapper.selectById(Long.valueOf(kw));
            users = byId == null ? new ArrayList<>() : new ArrayList<>(List.of(byId));
        } else {
            users = new ArrayList<>(sysUserMapper.selectByNicknameLike(kw, parseCursor(cursor), pageSize + 1));
        }

        // 搜到自己没意义，直接剔除
        users.removeIf(u -> Objects.equals(u.getUserId(), selfId));

        boolean hasMore = users.size() > pageSize;
        List<SysUserDO> page = hasMore ? users.subList(0, pageSize) : users;
        List<UserBrief> briefs = page.stream().map(u -> toBrief(selfId, u)).toList();
        String nextCursor = hasMore && !page.isEmpty()
                ? String.valueOf(page.get(page.size() - 1).getUserId()) : null;
        return new CursorPage<>(briefs, nextCursor, hasMore);
    }

    @Override
    public CursorPage<UserBrief> listFollowing(Long selfId, String cursor, int size) {
        return sliceByOffset(selfId, userFollowMapper.selectFolloweeIds(selfId), cursor, size);
    }

    @Override
    public CursorPage<UserBrief> listFollowers(Long selfId, String cursor, int size) {
        return sliceByOffset(selfId, userFollowMapper.selectFollowerIds(selfId), cursor, size);
    }

    @Override
    public UserBrief detail(Long selfId, Long targetId) {
        SysUserDO target = sysUserMapper.selectById(targetId);
        if (target == null) {
            throw exception(AUTH_USER_NOT_EXISTS);
        }
        return toBrief(selfId, target);
    }

    /**
     * 关注/粉丝用下标游标：关注关系变动不频繁，且顺序按关注时间，用 offset 分页足够稳定，
     * 比拼 "(id) 组合游标" 简单得多。
     */
    private CursorPage<UserBrief> sliceByOffset(Long selfId, List<Long> userIds, String cursor, int size) {
        if (userIds == null || userIds.isEmpty()) {
            return CursorPage.empty();
        }
        int pageSize = normalizeSize(size);
        int offset = parseOffset(cursor);
        if (offset >= userIds.size()) {
            return CursorPage.empty();
        }
        int end = Math.min(offset + pageSize, userIds.size());
        List<Long> slice = userIds.subList(offset, end);
        List<SysUserDO> users = sysUserMapper.selectByIdList(slice);
        // selectBatchIds 不保证顺序，按切片顺序重排
        List<UserBrief> briefs = new ArrayList<>(slice.size());
        for (Long uid : slice) {
            users.stream().filter(u -> Objects.equals(u.getUserId(), uid)).findFirst()
                    .ifPresent(u -> briefs.add(toBrief(selfId, u)));
        }
        String nextCursor = end < userIds.size() ? String.valueOf(end) : null;
        return new CursorPage<>(briefs, nextCursor, end < userIds.size());
    }

    private UserBrief toBrief(Long selfId, SysUserDO user) {
        boolean following = selfId != null
                && userFollowMapper.selectByFollowerAndFollowee(selfId, user.getUserId()) != null;
        boolean followedBy = selfId != null
                && userFollowMapper.selectByFollowerAndFollowee(user.getUserId(), selfId) != null;
        boolean blocked = selfId != null && imBlacklistService.isBlockedBetween(selfId, user.getUserId());
        return new UserBrief(user.getUserId(), user.getNickname(), user.getAvatarUrl(), user.getAuthLevel(),
                user.getGender(), following, followedBy, following && followedBy, blocked);
    }

    private int normalizeSize(int size) {
        if (size <= 0) {
            return DEFAULT_PAGE_SIZE;
        }
        return Math.min(size, MAX_PAGE_SIZE);
    }

    private Long parseCursor(String cursor) {
        if (StrUtil.isBlank(cursor)) {
            return null;
        }
        try {
            return Long.valueOf(cursor.trim());
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private int parseOffset(String cursor) {
        if (StrUtil.isBlank(cursor)) {
            return 0;
        }
        try {
            return Math.max(0, Integer.parseInt(cursor.trim()));
        } catch (NumberFormatException ex) {
            return 0;
        }
    }
}
