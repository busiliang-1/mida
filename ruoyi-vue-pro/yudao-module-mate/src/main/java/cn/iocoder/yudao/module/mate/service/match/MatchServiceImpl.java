package cn.iocoder.yudao.module.mate.service.match;

import cn.iocoder.yudao.module.mate.dal.dataobject.auth.SysUserDO;
import cn.iocoder.yudao.module.mate.dal.dataobject.match.MateLikeDO;
import cn.iocoder.yudao.module.mate.dal.dataobject.match.MateMatchDO;
import cn.iocoder.yudao.module.mate.dal.mysql.auth.SysUserMapper;
import cn.iocoder.yudao.module.mate.dal.mysql.match.MateLikeMapper;
import cn.iocoder.yudao.module.mate.dal.mysql.match.MateMatchMapper;
import cn.iocoder.yudao.module.mate.event.MatchCreatedEvent;
import cn.iocoder.yudao.module.mate.service.im.ImSessionService;
import cn.hutool.core.util.StrUtil;
import jakarta.annotation.Resource;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.geo.Circle;
import org.springframework.data.geo.Distance;
import org.springframework.data.geo.GeoResults;
import org.springframework.data.geo.Metrics;
import org.springframework.data.geo.Point;
import org.springframework.data.redis.connection.RedisGeoCommands.GeoLocation;
import org.springframework.data.redis.connection.RedisGeoCommands.GeoSearchCommandArgs;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.domain.geo.GeoReference;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.TimeUnit;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.mate.enums.ErrorCodeConstants.MATCH_QUOTA_EXCEEDED;
import static cn.iocoder.yudao.module.mate.enums.ErrorCodeConstants.PARAM_INVALID;

@Service
@Validated
public class MatchServiceImpl implements MatchService {

    private static final int FREE_SWIPE_DAILY_LIMIT = 50;
    /** 前端未带城市时回落到本地默认城市（西昌），与 C 端首启默认一致 */
    private static final String DEFAULT_CITY_CODE = "513401";
    /**
     * userId → 最近一次上报的城市码。
     * GEO 是按城市分 key 存的（{@code geo:online:{cityCode}}），只拿到 userId 无法定位到哪个 key，
     * 名片算距离时必须先有这张对照表。
     */
    private static final String GEO_USER_CITY_KEY = "geo:user:city";

    @Resource
    private MateLikeMapper likeMapper;
    @Resource
    private MateMatchMapper matchMapper;
    @Resource
    private SysUserMapper sysUserMapper;
    @Resource
    private StringRedisTemplate stringRedisTemplate;
    @Resource
    private ApplicationEventPublisher eventPublisher;
    @Resource
    private ImSessionService imSessionService;

    private String geoKey(String cityCode) {
        return "geo:online:" + cityCode;
    }

    @Override
    public void reportLocation(Long userId, Double longitude, Double latitude, String cityCode) {
        stringRedisTemplate.opsForGeo().add(geoKey(cityCode), new Point(longitude, latitude), userId.toString());
        // 记下"这个人在哪个城市的 GEO 里"，否则名片算距离时不知道去哪个 key 找
        if (StrUtil.isNotBlank(cityCode)) {
            stringRedisTemplate.opsForHash().put(GEO_USER_CITY_KEY, userId.toString(), cityCode);
        }
    }

    @Override
    public List<NearbyUser> nearby(Long userId, String cityCode, Double longitude, Double latitude, Double radiusKm) {
        SysUserDO me = sysUserMapper.selectById(userId);
        // 默认 10km：种子用户彼此相距 8-10km，3km 会一个都搜不到；上限 50km 防止全表扫描
        double radius = radiusKm == null ? 10.0 : Math.min(radiusKm, 50.0);
        GeoResults<GeoLocation<String>> results = stringRedisTemplate.opsForGeo().search(
                geoKey(cityCode),
                GeoReference.fromCoordinate(longitude, latitude),
                new Distance(radius, Metrics.KILOMETERS),
                GeoSearchCommandArgs.newGeoSearchArgs().includeDistance().sortAscending().limit(50));
        List<NearbyUser> list = new ArrayList<>();
        if (results == null) {
            return list;
        }
        for (var content : results.getContent()) {
            Long uid = Long.valueOf(content.getContent().getName());
            if (uid.equals(userId)) {
                continue;
            }
            SysUserDO u = sysUserMapper.selectById(uid);
            if (u == null) {
                continue;
            }
            double dist = content.getDistance().getValue();
            list.add(new NearbyUser(uid, u.getNickname(), u.getAuthLevel(), u.getSchoolId(), dist,
                    u.getAvatarUrl(), u.getGender()));
        }
        // 排序：同校优先(1.35) × (认证加权 + 距离衰减)
        Integer mySchool = me == null ? null : me.getSchoolId();
        list.sort(Comparator.comparingDouble((NearbyUser n) -> {
            double schoolCoef = (mySchool != null && mySchool.equals(n.schoolId())) ? 1.35 : 1.0;
            double authScore = (n.authLevel() == null ? 1 : n.authLevel()) / 3.0;
            double distDecay = 1.0 / (1.0 + n.distanceKm());
            return -(schoolCoef * (authScore + distDecay));
        }));
        return list;
    }

    @Override
    public List<NearbyUser> nearbySelf(Long userId, String cityCode, Double radiusKm, Integer gender) {
        String city = StrUtil.isBlank(cityCode) ? DEFAULT_CITY_CODE : cityCode;
        // 用"我上次上报的坐标"当圆心：前端不传经纬度，服务端也不能瞎猜
        List<Point> positions = stringRedisTemplate.opsForGeo().position(geoKey(city), userId.toString());
        Point self = positions == null || positions.isEmpty() ? null : positions.get(0);
        if (self == null) {
            return List.of();
        }
        List<NearbyUser> list = nearby(userId, city, self.getX(), self.getY(), radiusKm);
        if (gender == null) {
            return list;
        }
        return list.stream().filter(n -> Objects.equals(n.gender(), gender)).toList();
    }

    @Override
    public Double distanceKmBetween(Long me, Long target) {
        if (me == null || target == null || me.equals(target)) {
            // 自己到自己没有"距离"语义，返回未知，别让名片显示 0m
            return null;
        }
        String myCity = cityOf(me);
        if (!myCity.equals(cityOf(target))) {
            // 两人不在同一个城市 GEO key 里，跨 key 算不出真实距离：返回未知，不编一个
            return null;
        }
        // GEO 底层是 zset：任一方没上报过定位时 GEODIST 返回 null，
        // 而 Redisson 的距离转换器遇到 null 会抛 NPE（实测名片接口直接 500），所以先查成员是否存在
        String key = geoKey(myCity);
        if (stringRedisTemplate.opsForZSet().score(key, me.toString()) == null
                || stringRedisTemplate.opsForZSet().score(key, target.toString()) == null) {
            return null;
        }
        Distance distance = stringRedisTemplate.opsForGeo()
                .distance(key, me.toString(), target.toString(), Metrics.KILOMETERS);
        return distance == null ? null : distance.getValue();
    }

    /**
     * 取用户所在城市。老数据没写过对照表时按单城市部署的默认城市兜底；
     * 该用户若不在这个 GEO 里，GEODIST 返回 null，因此兜底不会造出假距离。
     */
    private String cityOf(Long userId) {
        Object city = stringRedisTemplate.opsForHash().get(GEO_USER_CITY_KEY, userId.toString());
        if (city == null || StrUtil.isBlank(city.toString())) {
            return DEFAULT_CITY_CODE;
        }
        return city.toString();
    }

    @Override
    public List<MatchItem> listMatches(Long userId, String cursor, int size) {
        int pageSize = size <= 0 ? 20 : Math.min(size, 50);
        Long beforeId = parseCursor(cursor);
        List<MateMatchDO> matches = matchMapper.selectByUser(userId, beforeId, pageSize);
        if (matches.isEmpty()) {
            return List.of();
        }
        return matches.stream().map(m -> {
            Long peerId = Objects.equals(m.getUserLowId(), userId) ? m.getUserHighId() : m.getUserLowId();
            SysUserDO peer = sysUserMapper.selectById(peerId);
            // 老数据/事件失败的匹配可能没回写 session_id。这里补齐：没有就按 matchId 幂等建一个单聊，
            // 否则前端拿不到真实会话，只能退化成"本地聊天"，消息永远发不到对方。
            Long sessionId = m.getSessionId();
            if (sessionId == null) {
                try {
                    sessionId = imSessionService.createSingleSession(m.getUserLowId(), m.getUserHighId(), m.getMatchId());
                    MateMatchDO update = new MateMatchDO();
                    update.setMatchId(m.getMatchId());
                    update.setSessionId(sessionId);
                    matchMapper.updateById(update);
                } catch (RuntimeException ignored) {
                    // 补齐失败不影响搭子列表展示，下次进入还会再试
                }
            }
            return new MatchItem(m.getMatchId(), peerId,
                    peer == null ? null : peer.getNickname(),
                    peer == null ? null : peer.getAvatarUrl(),
                    peer == null ? null : peer.getAuthLevel(),
                    peer == null ? null : peer.getSchoolId(),
                    sessionId, m.getSource(), m.getCreateTime());
        }).toList();
    }

    @Override
    public int remainSwipeQuota(Long userId) {
        String quotaKey = "swipe:quota:" + userId + ":" + LocalDate.now();
        String used = stringRedisTemplate.opsForValue().get(quotaKey);
        int usedCount = used == null ? 0 : Integer.parseInt(used);
        return Math.max(FREE_SWIPE_DAILY_LIMIT - usedCount, 0);
    }

    /** 游标非法一律按"从头开始"，不报 500 */
    private Long parseCursor(String cursor) {
        if (StrUtil.isBlank(cursor)) {
            return null;
        }
        try {
            return Long.parseLong(cursor.trim());
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    @Override
    public MateMatchDO swipe(Long userId, Long targetId, Integer action) {
        if (userId.equals(targetId)) {
            throw exception(PARAM_INVALID);
        }
        // 每日滑动配额（免费用户）
        String quotaKey = "swipe:quota:" + userId + ":" + LocalDate.now();
        Long count = stringRedisTemplate.opsForValue().increment(quotaKey);
        if (count != null && count == 1L) {
            stringRedisTemplate.expire(quotaKey, 1, TimeUnit.DAYS);
        }
        if (count != null && count > FREE_SWIPE_DAILY_LIMIT) {
            throw exception(MATCH_QUOTA_EXCEEDED);
        }
        // 写入单向动作（唯一约束 liker+likee）
        MateLikeDO like = likeMapper.selectByLikerAndLikee(userId, targetId);
        if (like == null) {
            likeMapper.insert(MateLikeDO.builder().likerId(userId).likeeId(targetId).action(action).build());
        } else {
            MateLikeDO up = new MateLikeDO();
            up.setLikeId(like.getLikeId());
            up.setAction(action);
            likeMapper.updateById(up);
        }
        if (action != 1) {
            return null;
        }
        // 反查对方是否也喜欢自己 → 双向匹配
        MateLikeDO reverse = likeMapper.selectByLikerAndLikee(targetId, userId);
        if (reverse == null || reverse.getAction() != 1) {
            return null;
        }
        long low = Math.min(userId, targetId);
        long high = Math.max(userId, targetId);
        MateMatchDO existing = matchMapper.selectByLowHigh(low, high);
        if (existing != null) {
            return existing;
        }
        MateMatchDO match = MateMatchDO.builder()
                .userLowId(low).userHighId(high).source(1).greetingUsed(0)
                .build();
        matchMapper.insert(match);
        eventPublisher.publishEvent(new MatchCreatedEvent(low, high, 1));
        return match;
    }

    @Override
    public List<FriendRequestItem> listFriendRequests(Long userId) {
        List<FriendRequestItem> items = new ArrayList<>();
        for (MateLikeDO like : likeMapper.selectByLikee(userId)) {
            Long requesterId = like.getLikerId();
            if (requesterId == null || requesterId.equals(userId)) {
                continue;
            }
            // 我已经表过态（喜欢/跳过）就说明处理过了
            if (likeMapper.selectByLikerAndLikee(userId, requesterId) != null) {
                continue;
            }
            long low = Math.min(userId, requesterId);
            long high = Math.max(userId, requesterId);
            if (matchMapper.selectByLowHigh(low, high) != null) {
                continue;
            }
            SysUserDO requester = sysUserMapper.selectById(requesterId);
            if (requester == null) {
                continue;
            }
            items.add(new FriendRequestItem(requesterId, requester.getNickname(), requester.getAvatarUrl(),
                    requester.getAuthLevel(), requester.getSchoolId(), like.getCreateTime()));
        }
        return items;
    }

    @Override
    public List<SentRequestItem> listSentFriendRequests(Long userId) {
        List<SentRequestItem> items = new ArrayList<>();
        for (MateLikeDO like : likeMapper.selectByLiker(userId)) {
            Long targetId = like.getLikeeId();
            if (targetId == null || targetId.equals(userId)) {
                continue;
            }
            // 对方已经表过态（同意/拒绝）就不算"等待回应"了
            if (likeMapper.selectByLikerAndLikee(targetId, userId) != null) {
                continue;
            }
            long low = Math.min(userId, targetId);
            long high = Math.max(userId, targetId);
            if (matchMapper.selectByLowHigh(low, high) != null) {
                continue;
            }
            SysUserDO target = sysUserMapper.selectById(targetId);
            if (target == null) {
                continue;
            }
            items.add(new SentRequestItem(targetId, target.getNickname(), target.getAvatarUrl(),
                    target.getAuthLevel(), target.getSchoolId(), like.getCreateTime()));
        }
        return items;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public MateMatchDO acceptFriendRequest(Long userId, Long requesterId) {
        if (userId.equals(requesterId)) {
            throw exception(PARAM_INVALID);
        }
        MateLikeDO incoming = likeMapper.selectByLikerAndLikee(requesterId, userId);
        if (incoming == null || !Objects.equals(incoming.getAction(), 1)) {
            throw exception(PARAM_INVALID);
        }
        long low = Math.min(userId, requesterId);
        long high = Math.max(userId, requesterId);
        MateMatchDO existing = matchMapper.selectByLowHigh(low, high);
        if (existing != null) {
            return existing;
        }
        // 同意 = 补上我的"喜欢"，双向成立
        MateLikeDO mine = likeMapper.selectByLikerAndLikee(userId, requesterId);
        if (mine == null) {
            likeMapper.insert(MateLikeDO.builder().likerId(userId).likeeId(requesterId).action(1).build());
        } else if (!Objects.equals(mine.getAction(), 1)) {
            MateLikeDO up = new MateLikeDO();
            up.setLikeId(mine.getLikeId());
            up.setAction(1);
            likeMapper.updateById(up);
        }
        try {
            matchMapper.insert(MateMatchDO.builder()
                    .userLowId(low).userHighId(high).source(1).greetingUsed(0).build());
        } catch (DuplicateKeyException ignored) {
            // 并发下已建过，直接复用
        }
        eventPublisher.publishEvent(new MatchCreatedEvent(low, high, 1));
        return matchMapper.selectByLowHigh(low, high);
    }

    @Override
    public void rejectFriendRequest(Long userId, Long requesterId) {
        if (userId.equals(requesterId)) {
            throw exception(PARAM_INVALID);
        }
        MateLikeDO mine = likeMapper.selectByLikerAndLikee(userId, requesterId);
        if (mine == null) {
            likeMapper.insert(MateLikeDO.builder().likerId(userId).likeeId(requesterId).action(2).build());
        } else {
            MateLikeDO up = new MateLikeDO();
            up.setLikeId(mine.getLikeId());
            up.setAction(2);
            likeMapper.updateById(up);
        }
    }

    @Override
    public boolean removeMatch(Long userId, Long peerId) {
        if (userId == null || peerId == null || userId.equals(peerId)) {
            throw exception(PARAM_INVALID);
        }
        long low = Math.min(userId, peerId);
        long high = Math.max(userId, peerId);
        MateMatchDO match = matchMapper.selectByLowHigh(low, high);
        if (match == null) {
            // 已经不是搭子：幂等成功，前端重复点不该弹错
            return false;
        }
        matchMapper.deleteById(match.getMatchId());
        return true;
    }

    @Override
    public void ensureFollowMatch(Long userId, Long targetId) {
        if (userId == null || targetId == null || userId.equals(targetId)) {
            return;
        }
        long low = Math.min(userId, targetId);
        long high = Math.max(userId, targetId);
        if (matchMapper.selectByLowHigh(low, high) != null) {
            return;
        }
        try {
            // 不发 MatchCreatedEvent：关注只是"成为搭子"，不该顺手开一个空会话把消息列表刷满
            matchMapper.insert(MateMatchDO.builder()
                    .userLowId(low).userHighId(high).source(MATCH_SOURCE_FOLLOW).greetingUsed(0)
                    .build());
        } catch (DuplicateKeyException ignored) {
            // 并发下另一条已经写入，幂等成功
        }
    }
}
