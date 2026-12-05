package cn.iocoder.yudao.module.mate.controller.v1.admin;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.mate.dal.dataobject.auth.SysUserDO;
import cn.iocoder.yudao.module.mate.dal.dataobject.goods.GoodsItemDO;
import cn.iocoder.yudao.module.mate.dal.dataobject.im.ImSessionDO;
import cn.iocoder.yudao.module.mate.dal.dataobject.match.MateDemandDO;
import cn.iocoder.yudao.module.mate.dal.dataobject.moment.MomentPostDO;
import cn.iocoder.yudao.module.mate.dal.dataobject.risk.RiskEventDO;
import cn.iocoder.yudao.module.mate.dal.dataobject.risk.RiskReportDO;
import cn.iocoder.yudao.module.mate.dal.dataobject.trade.WalletTransferDO;
import cn.iocoder.yudao.module.mate.dal.mysql.auth.SysUserMapper;
import cn.iocoder.yudao.module.mate.dal.mysql.goods.GoodsItemMapper;
import cn.iocoder.yudao.module.mate.dal.mysql.im.ImSessionMapper;
import cn.iocoder.yudao.module.mate.dal.mysql.match.MateDemandMapper;
import cn.iocoder.yudao.module.mate.dal.mysql.moment.MomentPostMapper;
import cn.iocoder.yudao.module.mate.dal.mysql.risk.RiskEventMapper;
import cn.iocoder.yudao.module.mate.dal.mysql.trade.WalletTransferMapper;
import cn.iocoder.yudao.module.mate.service.risk.ReportService;
import cn.iocoder.yudao.module.mate.service.risk.RiskService;
import cn.iocoder.yudao.module.mate.service.risk.SensitiveWordService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 风控")
@RestController
@RequestMapping("/api/v1/admin/risk")
@Validated
public class AdminRiskController {

    @Resource
    private ReportService reportService;
    @Resource
    private RiskService riskService;
    @Resource
    private SensitiveWordService sensitiveWordService;
    @Resource
    private RiskEventMapper riskEventMapper;
    @Resource
    private cn.iocoder.yudao.module.mate.dal.mysql.risk.RiskReportMapper riskReportMapper;
    @Resource
    private SysUserMapper sysUserMapper;
    @Resource
    private MomentPostMapper momentPostMapper;
    @Resource
    private GoodsItemMapper goodsItemMapper;
    @Resource
    private MateDemandMapper mateDemandMapper;
    @Resource
    private WalletTransferMapper walletTransferMapper;
    @Resource
    private ImSessionMapper imSessionMapper;

    @Schema(name = "AdminRiskReviewReqVO")
    public record ReviewReqVO(@NotNull Long reportId, @NotNull Integer action) {}
    public record BlacklistReqVO(@NotNull Long userId, Integer type, String reason) {}
    public record AuditCheckReqVO(String text) {}
    public record AddWordReqVO(@NotNull String word) {}
    public record ScoreReqVO(@NotNull Long userId, Integer scene, BigDecimal amount) {}

    @GetMapping("/report/page")
    @Operation(summary = "举报工单队列(游标)")
    @PreAuthorize("@ss.hasPermission('mate:risk:query')")
    public CommonResult<cn.iocoder.yudao.module.mate.framework.web.CursorResult<RiskReportDO>> reportPage(
            @RequestParam(required = false) String cursor,
            @RequestParam(defaultValue = "10") Integer size,
            @RequestParam(required = false) Integer status,
            @RequestParam(required = false) Integer targetType) {
        Long beforeId = (cursor == null || cursor.isBlank()) ? null : Long.valueOf(cursor);
        java.util.List<RiskReportDO> rows = riskReportMapper.selectCursorList(beforeId, size, status, targetType);
        boolean hasMore = rows.size() > size;
        if (hasMore) rows = rows.subList(0, size);
        rows.forEach(this::fillReportDisplay);
        String next = hasMore ? String.valueOf(rows.get(rows.size() - 1).getReportId()) : null;
        return success(cn.iocoder.yudao.module.mate.framework.web.CursorResult.of(
                new cn.iocoder.yudao.module.mate.framework.web.CursorPage<>(rows, next, hasMore)));
    }

    /** 后台举报列表补昵称和内容摘要，避免只给一串 ID */
    private void fillReportDisplay(RiskReportDO row) {
        row.setReporterNickname(nickname(row.getReporterId()));
        Integer type = row.getTargetType();
        Long targetId = row.getTargetId();
        if (targetId == null || type == null) {
            row.setTargetSummary("对象已不存在");
            return;
        }
        switch (type) {
            case 1 -> {
                SysUserDO user = sysUserMapper.selectById(targetId);
                if (user == null) {
                    row.setTargetSummary("用户已注销或不存在");
                    return;
                }
                row.setTargetOwnerId(user.getUserId());
                row.setTargetOwnerNickname(user.getNickname());
                row.setTargetSummary("用户账号 · 认证 L" + (user.getAuthLevel() == null ? 0 : user.getAuthLevel())
                        + " · 信用分 " + (user.getCreditScore() == null ? 0 : user.getCreditScore()));
            }
            case 2 -> {
                MomentPostDO post = momentPostMapper.selectById(targetId);
                if (post == null) {
                    row.setTargetSummary("动态已删除或不存在");
                    return;
                }
                row.setTargetOwnerId(post.getUserId());
                row.setTargetOwnerNickname(nickname(post.getUserId()));
                row.setTargetSummary(cut(post.getContent()));
            }
            case 3 -> {
                ImSessionDO session = imSessionMapper.selectById(targetId);
                if (session == null) {
                    row.setTargetSummary("会话已删除或不存在");
                    return;
                }
                row.setTargetSummary(session.getType() != null && session.getType() == 2
                        ? "群聊「" + (session.getName() == null ? "未命名" : session.getName()) + "」"
                        : "单聊会话");
            }
            case 4 -> {
                WalletTransferDO transfer = walletTransferMapper.selectById(targetId);
                if (transfer == null) {
                    row.setTargetSummary("转账单已删除或不存在");
                    return;
                }
                row.setTargetOwnerId(transfer.getPayeeId());
                row.setTargetOwnerNickname(nickname(transfer.getPayeeId()));
                row.setTargetSummary("转账 ¥" + transfer.getAmount()
                        + (transfer.getRemark() == null || transfer.getRemark().isBlank() ? "" : " · " + cut(transfer.getRemark())));
            }
            case 5 -> {
                GoodsItemDO goods = goodsItemMapper.selectById(targetId);
                if (goods == null) {
                    row.setTargetSummary("商品已删除或不存在");
                    return;
                }
                row.setTargetOwnerId(goods.getSellerId());
                row.setTargetOwnerNickname(nickname(goods.getSellerId()));
                row.setTargetSummary(cut(goods.getTitle() + (goods.getDescription() == null || goods.getDescription().isBlank()
                        ? "" : " · " + goods.getDescription())));
            }
            case 6 -> {
                MateDemandDO demand = mateDemandMapper.selectById(targetId);
                if (demand == null) {
                    row.setTargetSummary("搭子需求已删除或不存在");
                    return;
                }
                row.setTargetOwnerId(demand.getPublisherId());
                row.setTargetOwnerNickname(nickname(demand.getPublisherId()));
                row.setTargetSummary(cut(demand.getTitle() + (demand.getDescription() == null || demand.getDescription().isBlank()
                        ? "" : " · " + demand.getDescription())));
            }
            default -> row.setTargetSummary("未知对象类型");
        }
    }

    private String nickname(Long userId) {
        if (userId == null) return null;
        SysUserDO user = sysUserMapper.selectById(userId);
        return user == null ? null : user.getNickname();
    }

    private String cut(String text) {
        if (text == null || text.isBlank()) return "（无正文）";
        String clean = text.replaceAll("\\s+", " ").trim();
        return clean.length() <= 120 ? clean : clean.substring(0, 120) + "…";
    }

    @PutMapping("/report/review")
    @Operation(summary = "处置举报")
    @PreAuthorize("@ss.hasPermission('mate:risk:review')")
    public CommonResult<Boolean> review(@Valid @RequestBody ReviewReqVO reqVO) {
        reportService.reviewReport(reqVO.reportId(), reqVO.action(), SecurityFrameworkUtils.getLoginUserNickname());
        return success(true);
    }

    @PostMapping("/blacklist/add")
    @Operation(summary = "加入黑名单")
    @PreAuthorize("@ss.hasPermission('mate:risk:blacklist')")
    public CommonResult<Boolean> addBlacklist(@Valid @RequestBody BlacklistReqVO reqVO) {
        reportService.addBlacklist(reqVO.userId(), reqVO.type() == null ? 3 : reqVO.type(), reqVO.reason());
        return success(true);
    }

    @DeleteMapping("/blacklist/remove")
    @Operation(summary = "移出黑名单")
    @PreAuthorize("@ss.hasPermission('mate:risk:blacklist')")
    public CommonResult<Boolean> removeBlacklist(@RequestParam Long userId) {
        reportService.removeBlacklist(userId);
        return success(true);
    }

    @GetMapping("/event/list")
    @Operation(summary = "风险事件审计")
    @PreAuthorize("@ss.hasPermission('mate:risk:query')")
    public CommonResult<List<RiskEventDO>> eventList(@RequestParam Long userId) {
        return success(riskEventMapper.selectListByUser(userId));
    }

    @GetMapping("/audit/dict-version")
    @Operation(summary = "敏感词库版本")
    @PreAuthorize("@ss.hasPermission('mate:risk:query')")
    public CommonResult<Map<String, Object>> dictVersion() {
        return success(Map.of("version", sensitiveWordService.getDictVersion(),
                "words", sensitiveWordService.getWordCount()));
    }

    @PostMapping("/audit/check")
    @Operation(summary = "敏感词命中测试")
    @PreAuthorize("@ss.hasPermission('mate:risk:audit')")
    public CommonResult<SensitiveWordService.AuditResult> auditCheck(@RequestBody AuditCheckReqVO reqVO) {
        return success(sensitiveWordService.match(reqVO.text()));
    }

    @PostMapping("/audit/reload")
    @Operation(summary = "热加载新增敏感词")
    @PreAuthorize("@ss.hasPermission('mate:risk:audit')")
    public CommonResult<Integer> addWord(@Valid @RequestBody AddWordReqVO reqVO) {
        sensitiveWordService.addWord(reqVO.word());
        return success(sensitiveWordService.getDictVersion());
    }

    @PostMapping("/score")
    @Operation(summary = "风险评分(供转账准入/测试)")
    @PreAuthorize("@ss.hasPermission('mate:risk:score')")
    public CommonResult<RiskService.RiskResult> score(@Valid @RequestBody ScoreReqVO reqVO) {
        return success(riskService.evaluate(reqVO.userId(), reqVO.scene(), reqVO.amount()));
    }
}
