package cn.iocoder.yudao.module.mate.service.risk;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.mate.dal.dataobject.risk.RiskBlacklistDO;
import cn.iocoder.yudao.module.mate.dal.dataobject.risk.RiskReportDO;
import cn.iocoder.yudao.module.mate.dal.mysql.risk.RiskBlacklistMapper;
import cn.iocoder.yudao.module.mate.dal.mysql.risk.RiskReportMapper;
import cn.iocoder.yudao.module.mate.service.goods.GoodsService;
import cn.iocoder.yudao.module.mate.service.match.DemandService;
import cn.iocoder.yudao.module.mate.service.moment.MomentPostService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.mate.enums.ErrorCodeConstants.PARAM_INVALID;
import static cn.iocoder.yudao.module.mate.enums.ErrorCodeConstants.REPORT_NOT_EXISTS;
import static cn.iocoder.yudao.module.mate.enums.ErrorCodeConstants.REPORT_TARGET_NOT_EXISTS;
import static cn.iocoder.yudao.module.mate.enums.ErrorCodeConstants.RESOURCE_STATUS_INVALID;
import cn.iocoder.yudao.module.mate.dal.mysql.auth.SysUserMapper;
import cn.iocoder.yudao.module.mate.dal.mysql.goods.GoodsItemMapper;
import cn.iocoder.yudao.module.mate.dal.mysql.im.ImSessionMapper;
import cn.iocoder.yudao.module.mate.dal.mysql.match.MateDemandMapper;
import cn.iocoder.yudao.module.mate.dal.mysql.moment.MomentPostMapper;
import cn.iocoder.yudao.module.mate.dal.mysql.trade.WalletTransferMapper;
import cn.iocoder.yudao.module.mate.service.user.CreditService;

@Service
public class ReportServiceImpl implements ReportService {

    /** 举报对象类型：1用户 2动态 3会话 4转账 5二手 6搭子需求 */
    private static final int TARGET_USER = 1;
    private static final int TARGET_POST = 2;
    private static final int TARGET_SESSION = 3;
    private static final int TARGET_TRANSFER = 4;
    private static final int TARGET_GOODS = 5;
    private static final int TARGET_DEMAND = 6;

    @Resource
    private RiskReportMapper reportMapper;
    @Resource
    private RiskBlacklistMapper blacklistMapper;
    @Resource
    private DemandService demandService;
    @Resource
    private GoodsService goodsService;
    @Resource
    private MomentPostService momentPostService;
    @Resource
    private GoodsItemMapper goodsItemMapper;
    @Resource
    private MateDemandMapper mateDemandMapper;
    @Resource
    private MomentPostMapper momentPostMapper;
    @Resource
    private SysUserMapper sysUserMapper;
    @Resource
    private ImSessionMapper imSessionMapper;
    @Resource
    private WalletTransferMapper walletTransferMapper;
    @Resource
    private CreditService creditService;
    @Resource
    private cn.iocoder.yudao.module.mate.service.notify.NotificationService notificationService;

    @Override
    public Long createReport(Long reporterId, Integer targetType, Long targetId, Integer reason, String evidenceRef) {
        assertTargetExists(targetType, targetId);
        RiskReportDO report = RiskReportDO.builder()
                .reporterId(reporterId).targetType(targetType).targetId(targetId)
                .reason(reason).evidenceRef(evidenceRef).status(0)
                .deadlineAt(LocalDateTime.now().plusHours(24))
                .build();
        reportMapper.insert(report);
        return report.getReportId();
    }

    /**
     * 举报目标必须真实存在：否则可以对着不存在的 id 无限刷举报工单（B-13）。
     * 目标已软删同样视为不存在——逻辑删除由 BaseMapperX 的 selectById 过滤。
     */
    private void assertTargetExists(Integer targetType, Long targetId) {
        if (targetType == null || targetId == null) {
            throw exception(PARAM_INVALID);
        }
        boolean exists = switch (targetType) {
            case TARGET_USER -> sysUserMapper.selectById(targetId) != null;
            case TARGET_POST -> momentPostMapper.selectById(targetId) != null;
            case TARGET_SESSION -> imSessionMapper.selectById(targetId) != null;
            case TARGET_TRANSFER -> walletTransferMapper.selectById(targetId) != null;
            case TARGET_GOODS -> goodsItemMapper.selectById(targetId) != null;
            case TARGET_DEMAND -> mateDemandMapper.selectById(targetId) != null;
            // 1-6 之外的目标类型没有定义，属于参数问题而不是"目标不存在"
            default -> throw exception(PARAM_INVALID);
        };
        if (!exists) {
            throw exception(REPORT_TARGET_NOT_EXISTS);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void reviewReport(Long reportId, Integer action, String operator) {
        RiskReportDO report = reportMapper.selectById(reportId);
        if (report == null) {
            throw exception(REPORT_NOT_EXISTS);
        }
        if (report.getStatus() == 2 || report.getStatus() == 3) {
            throw exception(RESOURCE_STATUS_INVALID); // 已终态
        }
        RiskReportDO up = new RiskReportDO();
        up.setReportId(reportId);
        up.setStatus(action == 1 ? 2 : 3);
        reportMapper.updateById(up);

        // 处置结果必须回到用户端：驳回也发一条，举报人才能知道"我那条举报处理完了"
        notifyReporter(report, action, operator);

        if (action != 1) {
            return; // 驳回不动被举报内容
        }
        // 处置联动：查实即让被举报内容在用户端消失
        String reason = "举报查实，内容已被平台下架（处理人:" + operator + "）";
        if (report.getTargetType() == TARGET_USER) {
            // 1 用户 → 拉黑账号
            addBlacklist(report.getTargetId(), 3, "举报查实:" + operator);
        } else if (report.getTargetType() == TARGET_DEMAND) {
            demandService.takedownDemand(report.getTargetId(), reason);
        } else if (report.getTargetType() == TARGET_GOODS) {
            goodsService.takedown(report.getTargetId(), reason);
        } else if (report.getTargetType() == TARGET_POST) {
            momentPostService.takedown(report.getTargetId(), reason);
        }
        // 违规扣分：扣的是内容作者，不是举报人
        Long ownerId = resolveContentOwner(report.getTargetType(), report.getTargetId());
        if (ownerId != null) {
            creditService.change(ownerId, -20, CreditService.BIZ_REPORT_CONFIRMED,
                    "发布内容经核实违规并下架");
        }
    }

    /**
     * 给举报人写一条站内通知。驳回也写：用户提交举报后最想知道的就是"处理到哪一步了"。
     */
    private void notifyReporter(RiskReportDO report, Integer action, String operator) {
        if (report.getReporterId() == null) {
            return;
        }
        String target = targetLabel(report.getTargetType());
        String title = action == 1 ? "举报已查实" : "举报未通过";
        String content = action == 1
                ? "你举报的" + target + "经平台核实存在违规，已按规则处置（内容下架 / 账号限制）。处理人：" + operator
                : "你举报的" + target + "经平台核查未发现违规，本次不做处理。感谢反馈，处理人：" + operator;
        notificationService.send(report.getReporterId(), "risk_report", title, content,
                "report=" + report.getReportId());
    }

    private String targetLabel(Integer targetType) {
        if (targetType == null) {
            return "内容";
        }
        return switch (targetType) {
            case TARGET_USER -> "用户";
            case TARGET_POST -> "动态";
            case TARGET_GOODS -> "二手商品";
            case TARGET_DEMAND -> "搭子需求";
            case 3 -> "会话";
            case 4 -> "转账";
            default -> "内容";
        };
    }

    /** 被举报内容的作者；用户类举报直接就是目标 id */    private Long resolveContentOwner(Integer targetType, Long targetId) {
        if (targetType == null || targetId == null) {
            return null;
        }
        if (targetType == TARGET_USER) {
            return targetId;
        }
        if (targetType == TARGET_GOODS) {
            var goods = goodsItemMapper.selectById(targetId);
            return goods == null ? null : goods.getSellerId();
        }
        if (targetType == TARGET_DEMAND) {
            var demand = mateDemandMapper.selectById(targetId);
            return demand == null ? null : demand.getPublisherId();
        }
        if (targetType == TARGET_POST) {
            var post = momentPostMapper.selectById(targetId);
            return post == null ? null : post.getUserId();
        }
        return null;
    }

    @Override
    public PageResult<RiskReportDO> pageReport(PageParam pageParam, Integer status) {
        return reportMapper.selectPage(pageParam, status);
    }

    @Override
    public void addBlacklist(Long userId, Integer type, String reason) {
        blacklistMapper.insert(RiskBlacklistDO.builder()
                .userId(userId).type(type).reason(reason)
                .build());
    }

    @Override
    public void removeBlacklist(Long userId) {
        blacklistMapper.delete(new LambdaQueryWrapper<RiskBlacklistDO>()
                .eq(RiskBlacklistDO::getUserId, userId));
    }
}
