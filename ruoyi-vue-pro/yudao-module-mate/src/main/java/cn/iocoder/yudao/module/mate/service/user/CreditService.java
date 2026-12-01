package cn.iocoder.yudao.module.mate.service.user;

import cn.iocoder.yudao.module.mate.framework.web.CursorPage;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 信用分：分数本体存 sys_user.credit_score，变动明细存 mate_credit_log。
 * 规则参考芝麻信用：实名初始 600，正向行为小幅加分，违规行为明显扣分，区间固定 0-950。
 */
public interface CreditService {

    int MIN_SCORE = 0;
    int MAX_SCORE = 950;

    record CreditItem(Long id, Integer delta, Integer afterScore, String bizType, String reason,
                      LocalDateTime createTime) {
    }

    /** 加减分规则说明，前端"如何提升"区块直接渲染 */
    record CreditRule(String code, String name, Integer delta, String desc) {
    }

    record CreditDetail(Integer score, String level, String levelDesc, Integer nextLevelScore,
                        Integer nextLevelGap, List<CreditItem> logs, String nextCursor, Boolean hasMore,
                        List<CreditRule> rules) {
    }

    /** 分页查明细（游标） */
    CreditDetail getDetail(Long userId, String cursor, int size);

    /**
     * 记一笔分数变动。delta 正加负减；内部做 0-950 夹取，
     * 夹取后没有实际变化（比如已经 0 分还要扣）就不写流水，避免刷一片无意义的 0 变动。
     */
    int change(Long userId, int delta, String bizType, String reason);

    /** 业务类型常量 */
    String BIZ_AUTH = "AUTH";
    String BIZ_TRADE_DONE = "TRADE_DONE";
    String BIZ_PAY_ON_TIME = "PAY_ON_TIME";
    String BIZ_PAY_FROZEN = "PAY_FROZEN";
    String BIZ_REPORT_CONFIRMED = "REPORT_CONFIRMED";
    String BIZ_ORDER_TIMEOUT = "ORDER_TIMEOUT";
}
