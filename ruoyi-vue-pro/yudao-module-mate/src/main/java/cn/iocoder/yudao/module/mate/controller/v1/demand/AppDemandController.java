package cn.iocoder.yudao.module.mate.controller.v1.demand;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.mate.dal.dataobject.match.MateDemandDO;
import cn.iocoder.yudao.module.mate.dal.dataobject.match.MateSignupDO;
import cn.iocoder.yudao.module.mate.framework.auth.RequireAuthLevel;
import cn.iocoder.yudao.module.mate.framework.web.CursorPage;
import cn.iocoder.yudao.module.mate.framework.web.CursorResult;
import cn.iocoder.yudao.module.mate.service.match.DemandService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

/**
 * C 端搭子需求接口。统一 /api/v1/demands（RESTful + 游标分页）。
 */
@Tag(name = "用户端 - 搭子需求")
@RestController
@RequestMapping("/api/v1/demands")
@Validated
public class AppDemandController {

    @Resource
    private DemandService demandService;

    @Resource
    private cn.iocoder.yudao.module.mate.service.auth.AuthService authService;

    @Resource
    private cn.iocoder.yudao.module.mate.dal.mysql.im.ImSessionMapper imSessionMapper;

    public record CreateDemandReqVO(@NotBlank String title, @NotBlank String activityType,
                                    @NotNull LocalDateTime startTime, LocalDateTime endTime,
                                    @NotBlank String locationName, BigDecimal longitude, BigDecimal latitude,
                                    @NotBlank String cityCode, @NotNull Integer needCount,
                                    Integer genderLimit, Integer authLimit, Integer feeMode, String description) {}

    /** 编辑只允许改"内容"，人数/状态/归属一律由服务端维护 */
    public record UpdateDemandReqVO(String title, String activityType, LocalDateTime startTime,
                                    LocalDateTime endTime, String locationName, BigDecimal longitude,
                                    BigDecimal latitude, String cityCode, Integer needCount,
                                    Integer genderLimit, Integer authLimit, Integer feeMode, String description) {}
    public record SignupReqVO(String message) {}
    @Schema(name = "AppDemandSignupReviewReqVO")
    public record ReviewReqVO(@NotNull Integer action) {}

    /** 报名列表：发起者要看清是谁报的名，不能只给一串 userId */
    public record SignupVO(Long signupId, Long demandId, Long userId, String nickname,
                           Integer authLevel, Integer creditScore, Integer auditStatus,
                           String message, LocalDateTime createTime) {}

    /** 拼单进度：前端"实时跟进"直接轮询这一个接口即可 */
    public record ProgressRespVO(Long demandId, Integer status, Integer needCount, Integer joinedCount,
                                 Integer lack, Integer percent, LocalDateTime startTime) {}

    @PostMapping
    @Operation(summary = "发布需求单")
    @RequireAuthLevel(2)
    public CommonResult<Long> create(@Valid @RequestBody CreateDemandReqVO reqVO) {
        MateDemandDO demand = MateDemandDO.builder()
                .title(reqVO.title()).activityType(reqVO.activityType())
                .startTime(reqVO.startTime()).endTime(reqVO.endTime())
                .locationName(reqVO.locationName()).longitude(reqVO.longitude()).latitude(reqVO.latitude())
                .cityCode(reqVO.cityCode()).needCount(reqVO.needCount())
                .genderLimit(reqVO.genderLimit() == null ? 0 : reqVO.genderLimit())
                .authLimit(reqVO.authLimit() == null ? 1 : reqVO.authLimit())
                .feeMode(reqVO.feeMode() == null ? 0 : reqVO.feeMode())
                .description(reqVO.description())
                .build();
        return success(demandService.createDemand(SecurityFrameworkUtils.getLoginUserId(), demand));
    }

    @PutMapping("/{id}")
    @Operation(summary = "编辑需求（仅发起者，审核中/招募中可改）")
    @RequireAuthLevel(2)
    public CommonResult<Boolean> update(@PathVariable("id") Long id,
                                        @RequestBody UpdateDemandReqVO reqVO) {
        MateDemandDO patch = MateDemandDO.builder()
                .title(reqVO.title()).activityType(reqVO.activityType())
                .startTime(reqVO.startTime()).endTime(reqVO.endTime())
                .locationName(reqVO.locationName()).longitude(reqVO.longitude()).latitude(reqVO.latitude())
                .cityCode(reqVO.cityCode()).needCount(reqVO.needCount())
                .genderLimit(reqVO.genderLimit()).authLimit(reqVO.authLimit()).feeMode(reqVO.feeMode())
                .description(reqVO.description())
                .build();
        demandService.updateDemand(SecurityFrameworkUtils.getLoginUserId(), id, patch);
        return success(true);
    }

    @PostMapping("/{id}/submission")
    @Operation(summary = "提交草稿审核（草稿 → 审核中，仅发起者）")
    @RequireAuthLevel(2)
    public CommonResult<Boolean> submit(@PathVariable("id") Long id) {
        demandService.submitForAudit(SecurityFrameworkUtils.getLoginUserId(), id);
        return success(true);
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "删除需求（仅发起者，已成团/进行中不可删）")
    @RequireAuthLevel(2)
    public CommonResult<Boolean> delete(@PathVariable("id") Long id) {
        demandService.deleteDemand(SecurityFrameworkUtils.getLoginUserId(), id);
        return success(true);
    }

    @DeleteMapping("/{id}/participation")
    @Operation(summary = "退出需求（报名者退出，成团后退出一律回到招募中）")
    @RequireAuthLevel(2)
    public CommonResult<Boolean> quit(@PathVariable("id") Long id) {
        demandService.quitDemand(SecurityFrameworkUtils.getLoginUserId(), id);
        return success(true);
    }

    @GetMapping
    @Operation(summary = "需求广场(游标分页，sort=latest/hot/soon)")
    public CommonResult<CursorResult<MateDemandDO>> page(@RequestParam(required = false) String cursor,
                                                         @RequestParam(defaultValue = "10") Integer size,
                                                         @RequestParam(required = false) String cityCode,
                                                         @RequestParam(required = false) String activityType,
                                                         @RequestParam(required = false) Integer status,
                                                         @RequestParam(required = false) String sort) {
        CursorPage<MateDemandDO> page = demandService.cursorPage(cursor, size, cityCode, activityType, status, sort);
        return success(CursorResult.of(page));
    }

    @GetMapping("/mine")
    @Operation(summary = "我的需求（发起人视角，含审核中/已关闭）")
    public CommonResult<CursorResult<MateDemandDO>> mine(@RequestParam(required = false) String cursor,
                                                         @RequestParam(defaultValue = "10") Integer size) {
        CursorPage<MateDemandDO> page = demandService.cursorPageMine(
                SecurityFrameworkUtils.getLoginUserId(), cursor, size);
        return success(CursorResult.of(page));
    }

    @GetMapping("/{id}")
    @Operation(summary = "需求详情")
    public CommonResult<MateDemandDO> get(@PathVariable("id") Long id) {
        // 审核中/已关闭的需求只对发起者可见，其他人按"不存在"处理，避免泄露待审内容
        MateDemandDO demand = demandService.getDemandForViewer(id, SecurityFrameworkUtils.getLoginUserId());
        // 带上"我报没报名",前端才能区分 报名参加/审核中/进入群聊
        demand.setSignupStatus(demandService.getSignupStatus(id, SecurityFrameworkUtils.getLoginUserId()));
        // 成团后把群聊会话 id 带出去，底部"进入群聊"才不会空点
        var session = imSessionMapper.selectByDemandId(id);
        demand.setSessionId(session == null ? null : session.getSessionId());
        return success(demand);
    }

    @PostMapping("/{id}/signups")
    @Operation(summary = "报名")
    @RequireAuthLevel(2)
    public CommonResult<Long> signup(@PathVariable("id") Long id, @RequestBody(required = false) SignupReqVO reqVO) {
        String message = reqVO == null ? null : reqVO.message();
        return success(demandService.signup(SecurityFrameworkUtils.getLoginUserId(), id, message));
    }

    @PatchMapping("/{id}/signups/{signupId}")
    @Operation(summary = "审核报名(触发成团)")
    @RequireAuthLevel(2)
    public CommonResult<Boolean> review(@PathVariable("id") Long id, @PathVariable("signupId") Long signupId,
                                        @Valid @RequestBody ReviewReqVO reqVO) {
        demandService.reviewSignup(SecurityFrameworkUtils.getLoginUserId(), id, signupId, reqVO.action());
        return success(true);
    }

    @PostMapping("/{id}/formation")
    @Operation(summary = "手动成团")
    @RequireAuthLevel(2)
    public CommonResult<Boolean> formation(@PathVariable("id") Long id) {
        demandService.manualFormation(SecurityFrameworkUtils.getLoginUserId(), id);
        return success(true);
    }

    @GetMapping("/{id}/signups")
    @Operation(summary = "报名列表（发起者与已报名者可见，用于跟进拼单进度）")
    @RequireAuthLevel(2)
    public CommonResult<List<SignupVO>> signups(@PathVariable("id") Long id) {
        List<MateSignupDO> rows = demandService.listSignupsForOwner(SecurityFrameworkUtils.getLoginUserId(), id);
        java.util.Map<Long, cn.iocoder.yudao.module.mate.dal.dataobject.auth.SysUserDO> users =
                authService.getUsers(rows.stream().map(MateSignupDO::getUserId).filter(java.util.Objects::nonNull)
                                .distinct().toList())
                        .stream().collect(java.util.stream.Collectors.toMap(
                                cn.iocoder.yudao.module.mate.dal.dataobject.auth.SysUserDO::getUserId, u -> u,
                                (a, b) -> a));
        List<SignupVO> list = rows.stream().map(r -> {
            var user = users.get(r.getUserId());
            return new SignupVO(r.getSignupId(), r.getDemandId(), r.getUserId(),
                    user == null ? null : user.getNickname(),
                    authService.getAuthLevel(r.getUserId()),
                    r.getCreditSnapshot(), r.getAuditStatus(), r.getMessage(), r.getCreateTime());
        }).toList();
        return success(list);
    }

    @GetMapping("/{id}/progress")
    @Operation(summary = "拼单进度（可轮询）")
    public CommonResult<ProgressRespVO> progress(@PathVariable("id") Long id) {
        MateDemandDO demand = demandService.getDemandForViewer(id, SecurityFrameworkUtils.getLoginUserId());
        int need = demand.getNeedCount() == null ? 0 : demand.getNeedCount();
        int joined = demand.getJoinedCount() == null ? 0 : demand.getJoinedCount();
        int lack = Math.max(need - joined, 0);
        int percent = need <= 0 ? 100 : Math.min(100, joined * 100 / need);
        return success(new ProgressRespVO(demand.getDemandId(), demand.getStatus(), need, joined,
                lack, percent, demand.getStartTime()));
    }
}
