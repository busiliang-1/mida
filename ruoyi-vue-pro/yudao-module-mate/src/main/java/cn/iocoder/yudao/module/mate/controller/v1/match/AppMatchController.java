package cn.iocoder.yudao.module.mate.controller.v1.match;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.mate.dal.dataobject.match.MateMatchDO;
import cn.iocoder.yudao.module.mate.framework.auth.RequireAuthLevel;
import cn.iocoder.yudao.module.mate.service.match.MatchService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "用户端 - 匹配与附近")
@RestController
@RequestMapping("/api/v1/matches")
@Validated
public class AppMatchController {

    @Resource
    private MatchService matchService;

    public record LocationReqVO(@NotNull Double longitude, @NotNull Double latitude, @NotNull String cityCode) {}
    public record SwipeReqVO(@NotNull Long targetId, @NotNull Integer action) {}
    public record SwipeRespVO(Boolean matched, Long matchId) {}

    public record MatchVO(Long matchId, Long userId, String nickname, String avatarUrl, Integer authLevel,
                          Integer schoolId, Long sessionId, Integer source, LocalDateTime createdAt) {}

    public record MatchListVO(List<MatchVO> list, String nextCursor, boolean hasMore, Integer remainQuota) {}

    public record FriendRequestVO(Long requesterId, String nickname, String avatarUrl, Integer authLevel,
                                  Integer schoolId, LocalDateTime createdAt) {}

    public record FriendAcceptRespVO(Boolean matched, Long matchId, Long sessionId) {}

    @PostMapping("/location")
    @Operation(summary = "上报定位")
    @RequireAuthLevel(2)
    public CommonResult<Boolean> location(@Valid @RequestBody LocationReqVO reqVO) {
        matchService.reportLocation(SecurityFrameworkUtils.getLoginUserId(),
                reqVO.longitude(), reqVO.latitude(), reqVO.cityCode());
        return success(true);
    }

    @GetMapping("/nearby")
    @Operation(summary = "附近的人（指定坐标）")
    @RequireAuthLevel(2)
    public CommonResult<List<MatchService.NearbyUser>> nearby(@RequestParam String cityCode,
                                                              @RequestParam Double longitude,
                                                              @RequestParam Double latitude,
                                                              @RequestParam(required = false) Double radius) {
        return success(matchService.nearby(SecurityFrameworkUtils.getLoginUserId(),
                cityCode, longitude, latitude, radius));
    }

    @GetMapping
    @Operation(summary = "我的搭子（双向匹配列表，含剩余滑动次数）")
    @RequireAuthLevel(2)
    public CommonResult<MatchListVO> myMatches(@RequestParam(required = false) String cursor,
                                               @RequestParam(required = false, defaultValue = "20") Integer size) {
        Long userId = SecurityFrameworkUtils.getLoginUserId();
        List<MatchService.MatchItem> items = matchService.listMatches(userId, cursor, size);
        List<MatchVO> list = items.stream()
                .map(m -> new MatchVO(m.matchId(), m.peerUserId(), m.peerNickname(), m.peerAvatarUrl(),
                        m.peerAuthLevel(), m.peerSchoolId(), m.sessionId(), m.source(), m.matchedAt()))
                .toList();
        // 游标取最后一条的 matchId：雪花 ID 倒序，翻页不重不漏
        String nextCursor = list.size() < Math.max(size, 1) || list.isEmpty()
                ? null : String.valueOf(list.get(list.size() - 1).matchId());
        return success(new MatchListVO(list, nextCursor, nextCursor != null,
                matchService.remainSwipeQuota(userId)));
    }

    @GetMapping("/requests")
    @Operation(summary = "别人加我为搭子的申请列表")
    @RequireAuthLevel(2)
    public CommonResult<List<FriendRequestVO>> friendRequests() {
        Long userId = SecurityFrameworkUtils.getLoginUserId();
        return success(matchService.listFriendRequests(userId).stream()
                .map(r -> new FriendRequestVO(r.requesterId(), r.nickname(), r.avatarUrl(), r.authLevel(),
                        r.schoolId(), r.createdAt()))
                .toList());
    }

    @GetMapping("/requests/sent")
    @Operation(summary = "我发出的搭子申请（对方还没回应）")
    @RequireAuthLevel(2)
    public CommonResult<List<MatchService.SentRequestItem>> sentFriendRequests() {
        return success(matchService.listSentFriendRequests(SecurityFrameworkUtils.getLoginUserId()));
    }

    @PostMapping("/requests/{requesterId}/accept")
    @Operation(summary = "同意搭子申请（双向成立并开会话）")
    @RequireAuthLevel(2)
    public CommonResult<FriendAcceptRespVO> acceptFriendRequest(@PathVariable Long requesterId) {
        MateMatchDO match = matchService.acceptFriendRequest(
                SecurityFrameworkUtils.getLoginUserId(), requesterId);
        return success(new FriendAcceptRespVO(match != null, match == null ? null : match.getMatchId(),
                match == null ? null : match.getSessionId()));
    }

    @PostMapping("/requests/{requesterId}/reject")
    @Operation(summary = "拒绝搭子申请")
    @RequireAuthLevel(2)
    public CommonResult<Boolean> rejectFriendRequest(@PathVariable Long requesterId) {
        matchService.rejectFriendRequest(SecurityFrameworkUtils.getLoginUserId(), requesterId);
        return success(true);
    }

    @PostMapping("/swipes")
    @Operation(summary = "滑动喜欢/跳过")
    @RequireAuthLevel(2)
    public CommonResult<SwipeRespVO> swipe(@Valid @RequestBody SwipeReqVO reqVO) {
        MateMatchDO match = matchService.swipe(SecurityFrameworkUtils.getLoginUserId(),
                reqVO.targetId(), reqVO.action());
        return success(new SwipeRespVO(match != null, match == null ? null : match.getMatchId()));
    }
}
