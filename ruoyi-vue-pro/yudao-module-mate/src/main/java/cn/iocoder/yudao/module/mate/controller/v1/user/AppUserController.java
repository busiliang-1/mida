package cn.iocoder.yudao.module.mate.controller.v1.user;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.mate.dal.dataobject.auth.SysUserDO;
import cn.iocoder.yudao.module.mate.framework.auth.RequireAuthLevel;
import cn.iocoder.yudao.module.mate.service.auth.AuthService;
import cn.iocoder.yudao.module.mate.service.im.ImBlacklistService;
import cn.iocoder.yudao.module.mate.service.match.MatchService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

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

    public record ProfileVO(Long userId, String nickname, String avatarUrl, Integer authLevel,
                            Integer schoolId, Integer creditScore, Integer gender) {
    }

    public record UpdateProfileReqVO(@Size(max = 32) String nickname, @Size(max = 255) String avatarUrl) {
    }

    public record LocationReqVO(@NotNull Double longitude, @NotNull Double latitude, @NotNull String cityCode) {
    }

    public record CardVO(Long userId, String nickname, String avatarUrl, Integer authLevel, Integer schoolId,
                         Integer creditScore, Integer gender, Boolean blocked) {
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

    @PostMapping("/location")
    @Operation(summary = "上报定位（附近的人以此为中心）")
    @RequireAuthLevel(2)
    public CommonResult<Boolean> reportLocation(@Valid @RequestBody LocationReqVO reqVO) {
        matchService.reportLocation(getLoginUserId(), reqVO.longitude(), reqVO.latitude(), reqVO.cityCode());
        return success(true);
    }

    @GetMapping("/{id}/card")
    @Operation(summary = "他人名片（含是否已拉黑）")
    @RequireAuthLevel(1)
    public CommonResult<CardVO> card(@PathVariable("id") Long id) {
        Long me = getLoginUserId();
        SysUserDO user = authService.getUser(id);
        if (user == null) {
            throw exception(AUTH_USER_NOT_EXISTS);
        }
        return success(new CardVO(user.getUserId(), user.getNickname(), user.getAvatarUrl(),
                user.getAuthLevel(), user.getSchoolId(), user.getCreditScore(), user.getGender(),
                blacklistService.isBlockedBetween(me, id)));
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
                user.getSchoolId(), user.getCreditScore(), user.getGender());
    }
}
