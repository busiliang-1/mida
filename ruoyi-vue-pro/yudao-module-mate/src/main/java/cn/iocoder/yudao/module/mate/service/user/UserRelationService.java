package cn.iocoder.yudao.module.mate.service.user;

import cn.iocoder.yudao.module.mate.framework.web.CursorPage;

/**
 * 用户关系：搜索他人、关注/粉丝列表、主页关系状态。
 * "搭子/好友"在业务上等价于「互相关注」，单向关注不算好友，界面上应显示为陌生人。
 */
public interface UserRelationService {

    /**
     * 用户卡片。following=我是否关注他，followedBy=他是否关注我，mutual=互关（好友），
     * blocked=是否处于拉黑关系（任意方向）。
     */
    record UserBrief(Long userId, String nickname, String avatarUrl, Integer authLevel, Integer gender,
                     Boolean following, Boolean followedBy, Boolean mutual, Boolean blocked) {
    }

    /** 按昵称模糊或用户 ID 精确搜索（纯数字优先按 ID 查） */
    CursorPage<UserBrief> search(Long selfId, String keyword, String cursor, int size);

    /** 我关注的人 */
    CursorPage<UserBrief> listFollowing(Long selfId, String cursor, int size);

    /** 关注我的人 */
    CursorPage<UserBrief> listFollowers(Long selfId, String cursor, int size);

    /** 单个用户的关系详情 */
    UserBrief detail(Long selfId, Long targetId);
}
