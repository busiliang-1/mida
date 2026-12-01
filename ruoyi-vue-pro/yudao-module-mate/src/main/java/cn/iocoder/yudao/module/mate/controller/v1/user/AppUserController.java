package cn.iocoder.yudao.module.mate.controller.v1.user;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.mate.dal.dataobject.auth.SysUserDO;
import cn.iocoder.yudao.module.mate.framework.auth.RequireAuthLevel;
import cn.iocoder.yudao.module.mate.service.auth.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.mate.enums.ErrorCodeConstants.AUTH_USER_NOT_EXISTS;

/**
 * C 端用户资料接口。/api/v1/users。
 */
@Tag(name = "用户端 - 用户资料")
@RestController
@RequestMapping("/api/v1/users")
@Validated
public class AppUserController {

    @Resource
    private AuthService authService;
    @Resource
    private cn.iocoder.yudao.module.mate.service.match.MatchService matchService;

    public record ProfileRespVO(Long userId, String nickname, Integer authLevel, Integer schoolId,
                                Integer creditScore, Integer gender, String avatarUrl, String signature,
                                java.util.List<AuthService.BenefitItem> benefits) {}
    public record UpdateProfileReqVO(String nickname, String avatarUrl, Integer gender, String signature) {}
    /** 他人公开名片：脱敏，不含手机号/信用分 */
    public record CardRespVO(Long userId, String nickname, Integer authLevel, Integer schoolId,
                             Integer gender, String avatarUrl, String distance) {}

    @GetMapping("/profile")
    @Operation(summary = "本人资料与等级")
    @RequireAuthLevel(1)
    public CommonResult<ProfileRespVO> profile() {
        Long userId = SecurityFrameworkUtils.getLoginUserId();
        SysUserDO user = authService.getUser(userId);
        return success(new ProfileRespVO(user.getUserId(), user.getNickname(), user.getAuthLevel(),
                user.getSchoolId(), user.getCreditScore(), user.getGender(), user.getAvatarUrl(), user.getSignature(),
                authService.listActiveBenefits(userId)));
    }

    @PutMapping("/profile")
    @Operation(summary = "修改本人资料")
    @RequireAuthLevel(1)
    public CommonResult<Boolean> updateProfile(@Valid @RequestBody UpdateProfileReqVO reqVO) {
        authService.updateProfile(SecurityFrameworkUtils.getLoginUserId(),
                reqVO.nickname(), reqVO.avatarUrl(), reqVO.gender(), reqVO.signature());
        return success(true);
    }

    @GetMapping("/{id}/card")
    @Operation(summary = "他人公开名片(脱敏)")
    @RequireAuthLevel(2)
    public CommonResult<CardRespVO> card(@PathVariable("id") Long id) {
        SysUserDO user = authService.getUser(id);
        if (user == null) {
            throw exception(AUTH_USER_NOT_EXISTS);
        }
        return success(new CardRespVO(user.getUserId(), user.getNickname(), user.getAuthLevel(),
                user.getSchoolId(), user.getGender(), user.getAvatarUrl(),
                matchService.fuzzyDistance(SecurityFrameworkUtils.getLoginUserId(), id)));
    }
}
