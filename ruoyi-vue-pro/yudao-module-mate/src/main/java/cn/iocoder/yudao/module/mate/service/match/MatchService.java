package cn.iocoder.yudao.module.mate.service.match;

import cn.iocoder.yudao.module.mate.dal.dataobject.match.MateMatchDO;

import java.time.LocalDateTime;
import java.util.List;

/**
 * M2 滑动匹配 + 附近的人 Service。
 */
public interface MatchService {

    /** 附近用户卡片 */
    record NearbyUser(Long userId, String nickname, Integer authLevel, Integer schoolId, Double distanceKm,
                      String avatarUrl, Integer gender) {}

    /** 我的搭子（双向匹配）列表项 */
    record MatchItem(Long matchId, Long peerUserId, String peerNickname, String peerAvatarUrl,
                     Integer peerAuthLevel, Integer peerSchoolId, Long sessionId, Integer source,
                     LocalDateTime matchedAt) {}

    /** 别人加我为搭子、我还没处理的申请 */
    record FriendRequestItem(Long requesterId, String nickname, String avatarUrl, Integer authLevel,
                             Integer schoolId, LocalDateTime createdAt) {}

    /** 上报定位，写入 Redis GEO */
    void reportLocation(Long userId, Double longitude, Double latitude, String cityCode);

    /** 附近的人：GEO 半径查询 + 同校优先/认证加权排序 */
    List<NearbyUser> nearby(Long userId, String cityCode, Double longitude, Double latitude, Double radiusKm);

    /**
     * 附近的人（以"我上次上报的定位"为中心）。
     * 定位来自 Redis GEO，未上报过返回空列表——不猜坐标，避免把外地用户当成附近。
     */
    List<NearbyUser> nearbySelf(Long userId, String cityCode, Double radiusKm, Integer gender);

    /**
     * 两人之间的距离（公里），供名片等单点查询使用。
     *
     * <p>与 {@link #nearbySelf} 同源（Redis GEO），保证"附近的人 251m"和"名片 251m"一致。
     * 任一方未上报定位、或两人不在同一城市 GEO key 下时返回 {@code null}——
     * 算不出来就说"未知"，不能用前端 mock 顶替成一个假距离。</p>
     */
    Double distanceKmBetween(Long me, Long target);

    /** 我的搭子：user_low/user_high 任一为我的匹配，按匹配时间倒序游标 */
    List<MatchItem> listMatches(Long userId, String cursor, int size);

    /** 当日剩余滑动次数（前端展示配额用） */
    int remainSwipeQuota(Long userId);

    /** 滑动：action=1喜欢2跳过。双向喜欢返回匹配关系，否则 null */
    MateMatchDO swipe(Long userId, Long targetId, Integer action);

    /** 别人加我、我还没处理的搭子申请（已互相喜欢/已成搭子的不算） */
    List<FriendRequestItem> listFriendRequests(Long userId);

    /** 我发出的搭子申请、对方还没回应（交友页"等待回应"点进去看这个） */
    record SentRequestItem(Long userId, String nickname, String avatarUrl, Integer authLevel,
                           Integer schoolId, LocalDateTime createdAt) {}

    List<SentRequestItem> listSentFriendRequests(Long userId);

    /** 同意搭子申请：补一条我的喜欢 → 双向匹配 → 开会话 */
    MateMatchDO acceptFriendRequest(Long userId, Long requesterId);

    /**
     * 删除搭子（解绑双向关系）。
     *
     * <p>关系只有一条 user_low/user_high 记录，删掉即双方同时解除；
     * 已经不是搭子时按幂等成功处理，重复点击不报错。
     * 会话不动：单聊会话是双方共享的，历史上也没有"单方删除会话"的服务端能力，
     * 前端删除会话本来就是本地隐藏。
     *
     * @return true 表示确实删掉了一条关系
     */
    boolean removeMatch(Long userId, Long peerId);

    /** 拒绝搭子申请：把我的动作记成跳过，之后不再出现 */
    void rejectFriendRequest(Long userId, Long requesterId);

    /**
     * 互相关注升级为搭子：关注是 M5 的关系，搭子列表却读 mate_match，
     * 两边不打通会出现"互关了但我的搭子里没有、建群时也选不到人"。
     * 这里只补一条匹配记录（幂等），不额外开会话，避免关注动作带来一堆空会话。
     */
    void ensureFollowMatch(Long userId, Long targetId);

    /** 匹配来源：1 滑动 2 成团 3 附近 4 关注 */
    int MATCH_SOURCE_FOLLOW = 4;
}
