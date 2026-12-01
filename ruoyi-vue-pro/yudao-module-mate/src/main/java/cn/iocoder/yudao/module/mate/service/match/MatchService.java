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

    /** 上报定位，写入 Redis GEO */
    void reportLocation(Long userId, Double longitude, Double latitude, String cityCode);

    /** 附近的人：GEO 半径查询 + 同校优先/认证加权排序 */
    List<NearbyUser> nearby(Long userId, String cityCode, Double longitude, Double latitude, Double radiusKm);

    /**
     * 附近的人（以"我上次上报的定位"为中心）。
     * 定位来自 Redis GEO，未上报过返回空列表——不猜坐标，避免把外地用户当成附近。
     */
    List<NearbyUser> nearbySelf(Long userId, String cityCode, Double radiusKm, Integer gender);

    /** 我的搭子：user_low/user_high 任一为我的匹配，按匹配时间倒序游标 */
    List<MatchItem> listMatches(Long userId, String cursor, int size);

    /** 当日剩余滑动次数（前端展示配额用） */
    int remainSwipeQuota(Long userId);

    /** 滑动：action=1喜欢2跳过。双向喜欢返回匹配关系，否则 null */
    MateMatchDO swipe(Long userId, Long targetId, Integer action);
}
