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
import static cn.iocoder.yudao.module.mate.enums.ErrorCodeConstants.REPORT_NOT_EXISTS;
import static cn.iocoder.yudao.module.mate.enums.ErrorCodeConstants.RESOURCE_STATUS_INVALID;

@Service
public class ReportServiceImpl implements ReportService {

    /** 举报对象类型：1用户 2动态 3会话 4转账 5二手 6搭子需求 */
    private static final int TARGET_USER = 1;
    private static final int TARGET_POST = 2;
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

    @Override
    public Long createReport(Long reporterId, Integer targetType, Long targetId, Integer reason, String evidenceRef) {
        RiskReportDO report = RiskReportDO.builder()
                .reporterId(reporterId).targetType(targetType).targetId(targetId)
                .reason(reason).evidenceRef(evidenceRef).status(0)
                .deadlineAt(LocalDateTime.now().plusHours(24))
                .build();
        reportMapper.insert(report);
        return report.getReportId();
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
