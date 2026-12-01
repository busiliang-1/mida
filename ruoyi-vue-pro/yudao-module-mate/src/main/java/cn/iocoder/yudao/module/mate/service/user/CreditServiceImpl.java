package cn.iocoder.yudao.module.mate.service.user;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.mate.dal.dataobject.auth.SysUserDO;
import cn.iocoder.yudao.module.mate.dal.dataobject.user.CreditLogDO;
import cn.iocoder.yudao.module.mate.dal.mysql.auth.SysUserMapper;
import cn.iocoder.yudao.module.mate.dal.mysql.user.CreditLogMapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.mate.enums.ErrorCodeConstants.AUTH_USER_NOT_EXISTS;

@Service
@Validated
public class CreditServiceImpl implements CreditService {

    private static final int DEFAULT_PAGE_SIZE = 20;
    private static final int MAX_PAGE_SIZE = 50;

    @Resource
    private SysUserMapper sysUserMapper;
    @Resource
    private CreditLogMapper creditLogMapper;

    /** 加减分规则：前端"如何提升信用分"直接渲染这张表，改规则只改这里 */
    private static final List<CreditRule> RULES = List.of(
            new CreditRule(BIZ_AUTH, "完成实名/学校认证", 600, "认证通过后建立基础信用，初始 600 分"),
            new CreditRule(BIZ_TRADE_DONE, "完成一笔二手交易", 2, "订单状态走到已完成，买卖双方各加 2 分"),
            new CreditRule(BIZ_PAY_ON_TIME, "按时支付订单", 1, "在支付截止时间内完成付款"),
            new CreditRule(BIZ_PAY_FROZEN, "支付密码连续错误被冻结", -10, "连续错误 5 次触发冻结，同时扣减信用分"),
            new CreditRule(BIZ_ORDER_TIMEOUT, "下单后超时未支付", -5, "占用卖家商品却未付款，订单自动关闭"),
            new CreditRule(BIZ_REPORT_CONFIRMED, "举报被查实（违规内容）", -20, "发布的内容经核实违规并下架")
    );

    @Override
    public CreditDetail getDetail(Long userId, String cursor, int size) {
        SysUserDO user = sysUserMapper.selectById(userId);
        if (user == null) {
            throw exception(AUTH_USER_NOT_EXISTS);
        }
        int score = user.getCreditScore() == null ? 0 : user.getCreditScore();
        int pageSize = normalizeSize(size);
        List<CreditLogDO> rows = creditLogMapper.selectByUser(userId, parseCursor(cursor), pageSize + 1);
        boolean hasMore = rows.size() > pageSize;
        List<CreditLogDO> page = hasMore ? new ArrayList<>(rows.subList(0, pageSize)) : new ArrayList<>(rows);
        page.sort(Comparator.comparing(CreditLogDO::getId).reversed());
        List<CreditItem> items = page.stream()
                .map(l -> new CreditItem(l.getId(), l.getDelta(), l.getAfterScore(), l.getBizType(),
                        l.getReason(), l.getCreateTime()))
                .toList();
        String nextCursor = hasMore && !page.isEmpty() ? String.valueOf(page.get(page.size() - 1).getId()) : null;
        int nextLevel = nextLevelScore(score);
        return new CreditDetail(score, levelOf(score), levelDescOf(score),
                nextLevel >= 0 ? nextLevel : null, nextLevel >= 0 ? Math.max(0, nextLevel - score) : null,
                items, nextCursor, hasMore, RULES);
    }

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
    public int change(Long userId, int delta, String bizType, String reason) {
        if (userId == null || delta == 0) {
            return 0;
        }
        SysUserDO before = sysUserMapper.selectById(userId);
        if (before == null) {
            return 0;
        }
        // 用 SQL 里的 GREATEST/LEAST 做区间夹取，避免"读-改-写"把并发加分覆盖掉
        if (sysUserMapper.addCreditScore(userId, delta) == 0) {
            return 0;
        }
        SysUserDO after = sysUserMapper.selectById(userId);
        int afterScore = after == null || after.getCreditScore() == null ? 0 : after.getCreditScore();
        int beforeScore = before.getCreditScore() == null ? 0 : before.getCreditScore();
        int realDelta = afterScore - beforeScore;
        if (realDelta == 0) {
            // 已经顶到 0 或 950，不写一条 0 变动去污染明细
            return afterScore;
        }
        creditLogMapper.insert(CreditLogDO.builder()
                .userId(userId).delta(realDelta).afterScore(afterScore)
                .bizType(bizType).reason(reason).build());
        return afterScore;
    }

    static String levelOf(int score) {
        if (score >= 700) {
            return "极好";
        }
        if (score >= 650) {
            return "优秀";
        }
        if (score >= 600) {
            return "良好";
        }
        if (score >= 500) {
            return "中等";
        }
        return "较差";
    }

    static String levelDescOf(int score) {
        if (score >= 700) {
            return "信用极好，交易与转账不受限制";
        }
        if (score >= 650) {
            return "信用优秀，可享受优先匹配";
        }
        if (score >= 600) {
            return "信用良好，保持按时履约可继续涨分";
        }
        if (score >= 500) {
            return "信用中等，注意按时完成交易";
        }
        return "信用较差，存在违约记录，请尽快修复";
    }

    /** 下一个等级门槛；已到顶返回 -1 */
    static int nextLevelScore(int score) {
        if (score < 500) {
            return 500;
        }
        if (score < 600) {
            return 600;
        }
        if (score < 650) {
            return 650;
        }
        if (score < 700) {
            return 700;
        }
        return -1;
    }

    private int normalizeSize(int size) {
        if (size <= 0) {
            return DEFAULT_PAGE_SIZE;
        }
        return Math.min(size, MAX_PAGE_SIZE);
    }

    private Long parseCursor(String cursor) {
        if (StrUtil.isBlank(cursor)) {
            return null;
        }
        try {
            return Long.valueOf(cursor.trim());
        } catch (NumberFormatException ex) {
            return null;
        }
    }
}
