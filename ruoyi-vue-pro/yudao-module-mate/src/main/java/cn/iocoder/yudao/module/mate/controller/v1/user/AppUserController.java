package cn.iocoder.yudao.module.mate.controller.v1.user;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.mate.dal.dataobject.auth.SysUserDO;
import cn.iocoder.yudao.module.mate.framework.auth.RequireAuthLevel;
import cn.iocoder.yudao.module.mate.service.auth.AuthService;
import cn.iocoder.yudao.module.mate.service.im.ImBlacklistService;
import cn.iocoder.yudao.module.mate.service.match.MatchService;
import cn.iocoder.yudao.module.mate.service.user.CreditService;
import cn.iocoder.yudao.module.mate.service.user.UserRelationService;
import cn.iocoder.yudao.module.mate.framework.web.CursorPage;
import cn.iocoder.yudao.module.mate.framework.web.DistanceText;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;
import static cn.iocoder.yudao.module.mate.enums.ErrorCodeConstants.AUTH_USER_NOT_EXISTS;
import static cn.iocoder.yudao.module.mate.enums.ErrorCodeConstants.UNAUTHORIZED;

/**
 * C 端用户资料 / 名片 / 定位上报。
 * 前端统一走 /users 前缀（资料页、名片弹窗、附近上报都在这组），
 * 与 /auth/profile 是同一份数据的两个入口，避免前端为改路径再做一次适配。
 */
@Tag(name = "用户端 - 用户资料与名片")
@RestController
@RequestMapping("/api/v1/users")
@Validated
public class AppUserController {

    @Resource
    private AuthService authService;
    @Resource
    private MatchService matchService;
    @Resource
    private ImBlacklistService blacklistService;
    @Resource
    private UserRelationService userRelationService;
    @Resource
    private CreditService creditService;

    public record ProfileVO(@Schema(description = "用户 ID：生产为雪花号（15-19 位），测试/种子数据为 4 位短 ID；纯数字，前端不要写死长度") Long userId, String nickname, String avatarUrl, Integer authLevel,
                            Integer schoolId, Integer creditScore, Integer gender,
                            String phone, String phoneFull) {
    }

    @Schema(name = "UserUpdateProfileReqVO")
    public record UpdateProfileReqVO(@Size(max = 32) String nickname, @Size(max = 255) String avatarUrl) {
    }

    public record ChangePhoneReqVO(@NotBlank @Pattern(regexp = "^1[3-9]\\d{9}$", message = "手机号格式不正确") String newPhone,
                                   @NotBlank String code) {
    }

    @Schema(name = "UserLocationReqVO")
    public record LocationReqVO(@NotNull Double longitude, @NotNull Double latitude, @NotNull String cityCode) {
    }

    public record CardVO(@Schema(description = "用户 ID：生产为雪花号（15-19 位），测试/种子数据为 4 位短 ID；纯数字，前端不要写死长度") Long userId, String nickname, String avatarUrl, Integer authLevel, Integer schoolId,
                         Integer creditScore, Integer gender, Boolean blocked,
                         // 关系状态：我关注他 / 他关注我 / 互关=搭子
                         Boolean following, Boolean followedBy, Boolean mutual,
                         // 距离：与"附近的人"同源，未上报定位时为 null（前端显示"附近"，不要用 mock 顶替）
                         Double distanceKm, String distance, String distanceTier) {
    }

    public record UserBriefVO(@Schema(description = "用户 ID：生产为雪花号（15-19 位），测试/种子数据为 4 位短 ID；纯数字，前端不要写死长度") Long userId, String nickname, String avatarUrl, Integer authLevel, Integer gender,
                              Boolean following, Boolean followedBy, Boolean mutual, Boolean blocked) {
    }

    public record UserBriefPageVO(List<UserBriefVO> list, String nextCursor, Boolean hasMore) {
    }

    @GetMapping("/profile")
    @Operation(summary = "本人资料")
    @RequireAuthLevel(1)
    public CommonResult<ProfileVO> profile() {
        return success(toProfile(requireUser()));
    }

    @PutMapping("/profile")
    @Operation(summary = "更新本人资料（昵称/头像）")
    @RequireAuthLevel(1)
    public CommonResult<ProfileVO> updateProfile(@Valid @RequestBody UpdateProfileReqVO reqVO) {
        Long userId = getLoginUserId();
        authService.updateProfile(userId, reqVO.nickname(), reqVO.avatarUrl());
        return success(toProfile(authService.getUser(userId)));
    }

    @PutMapping("/phone")
    @Operation(summary = "换绑登录手机号（新号 + 新号验证码）")
    @RequireAuthLevel(1)
    public CommonResult<ProfileVO> changePhone(@Valid @RequestBody ChangePhoneReqVO reqVO) {
        Long userId = getLoginUserId();
        authService.changePhone(userId, reqVO.newPhone(), reqVO.code());
        return success(toProfile(authService.getUser(userId)));
    }

    @PostMapping("/location")
    @Operation(summary = "上报定位（附近的人以此为中心）")
    @RequireAuthLevel(2)
    public CommonResult<Boolean> reportLocation(@Valid @RequestBody LocationReqVO reqVO) {
        matchService.reportLocation(getLoginUserId(), reqVO.longitude(), reqVO.latitude(), reqVO.cityCode());
        return success(true);
    }

    @GetMapping("/{id}/card")
    @Operation(summary = "他人名片（含是否已拉黑 / 距离档位）")
    @RequireAuthLevel(1)
    public CommonResult<CardVO> card(@PathVariable("id") Long id) {
        Long me = getLoginUserId();
        SysUserDO user = authService.getUser(id);
        if (user == null) {
            throw exception(AUTH_USER_NOT_EXISTS);
        }
        UserRelationService.UserBrief brief = userRelationService.detail(me, id);
        // 距离必须和"附近的人"同一数据源，否则同一用户两处距离不一致（缺陷 P1-3）
        Double distanceKm = matchService.distanceKmBetween(me, id);
        return success(new CardVO(user.getUserId(), user.getNickname(), user.getAvatarUrl(),
                user.getAuthLevel(), user.getSchoolId(), user.getCreditScore(), user.getGender(),
                blacklistService.isBlockedBetween(me, id),
                brief.following(), brief.followedBy(), brief.mutual(),
                distanceKm, DistanceText.of(distanceKm), DistanceText.tier(distanceKm)));
    }

    @GetMapping("/credit")
    @Operation(summary = "我的信用分详情（分数/等级/变动明细/规则）")
    @RequireAuthLevel(1)
    public CommonResult<CreditService.CreditDetail> credit(
            @RequestParam(value = "cursor", required = false) String cursor,
            @RequestParam(value = "size", required = false, defaultValue = "20") Integer size) {
        return success(creditService.getDetail(getLoginUserId(), cursor, size));
    }

    @GetMapping("/search")
    @Operation(summary = "搜索用户（昵称模糊 / 用户ID精确）")
    @RequireAuthLevel(2)
    public CommonResult<UserBriefPageVO> search(@RequestParam("keyword") String keyword,
                                                @RequestParam(value = "cursor", required = false) String cursor,
                                                @RequestParam(value = "size", required = false, defaultValue = "20") Integer size) {
        return success(toPage(userRelationService.search(getLoginUserId(), keyword, cursor, size)));
    }

    @GetMapping("/following")
    @Operation(summary = "我关注的人")
    @RequireAuthLevel(2)
    public CommonResult<UserBriefPageVO> following(@RequestParam(value = "cursor", required = false) String cursor,
                                                   @RequestParam(value = "size", required = false, defaultValue = "20") Integer size) {
        return success(toPage(userRelationService.listFollowing(getLoginUserId(), cursor, size)));
    }

    @GetMapping("/followers")
    @Operation(summary = "关注我的人")
    @RequireAuthLevel(2)
    public CommonResult<UserBriefPageVO> followers(@RequestParam(value = "cursor", required = false) String cursor,
                                                   @RequestParam(value = "size", required = false, defaultValue = "20") Integer size) {
        return success(toPage(userRelationService.listFollowers(getLoginUserId(), cursor, size)));
    }

    private UserBriefPageVO toPage(CursorPage<UserRelationService.UserBrief> page) {
        List<UserBriefVO> list = page.list().stream()
                .map(b -> new UserBriefVO(b.userId(), b.nickname(), b.avatarUrl(), b.authLevel(), b.gender(),
                        b.following(), b.followedBy(), b.mutual(), b.blocked()))
                .toList();
        return new UserBriefPageVO(list, page.nextCursor(), page.hasMore());
    }

    private SysUserDO requireUser() {
        Long userId = SecurityFrameworkUtils.getLoginUserId();
        if (userId == null) {
            throw exception(UNAUTHORIZED);
        }
        SysUserDO user = authService.getUser(userId);
        if (user == null) {
            throw exception(AUTH_USER_NOT_EXISTS);
        }
        return user;
    }

    private ProfileVO toProfile(SysUserDO user) {
        return new ProfileVO(user.getUserId(), user.getNickname(), user.getAvatarUrl(), user.getAuthLevel(),
                user.getSchoolId(), user.getCreditScore(), user.getGender(),
                authService.getMaskedPhone(user.getUserId()), authService.getFullPhone(user.getUserId()));
    }
}
