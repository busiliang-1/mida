package cn.iocoder.yudao.module.mate.listener.trade;

import cn.iocoder.yudao.module.mate.event.DemandFormedEvent;
import cn.iocoder.yudao.module.mate.event.DemandMemberExitedEvent;
import cn.iocoder.yudao.module.mate.service.trade.SplitOrderService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import static org.springframework.transaction.event.TransactionPhase.AFTER_COMMIT;

/**
 * 成团 → 生成分摊草稿（status=0），等活动结束后由发起人填总额。
 * 与 M3 的建群监听器并行消费同一个事件，互不依赖。
 */
@Slf4j
@Component
public class SplitOrderEventListener {

    @Resource
    private SplitOrderService splitOrderService;

    @TransactionalEventListener(phase = AFTER_COMMIT, fallbackExecution = true)
    public void onDemandFormed(DemandFormedEvent event) {
        try {
            Long splitId = splitOrderService.createDraft(event.demandId(), event.publisherId(), event.joinedCount());
            log.info("[onDemandFormed][demandId({}) splitId({}) 分摊草稿就绪，人数 {}]",
                    event.demandId(), splitId, event.joinedCount());
        } catch (RuntimeException ex) {
            log.error("[onDemandFormed][demandId({}) 生成分摊草稿失败]", event.demandId(), ex);
        }
    }

    @TransactionalEventListener(phase = AFTER_COMMIT, fallbackExecution = true)
    public void onDemandMemberExited(DemandMemberExitedEvent event) {
        try {
            splitOrderService.syncMemberCount(event.demandId(), event.memberCount());
            log.info("[onDemandMemberExited][demandId({}) userId({}) 分摊人数校准为 {}]",
                    event.demandId(), event.userId(), event.memberCount());
        } catch (RuntimeException ex) {
            log.error("[onDemandMemberExited][demandId({}) 分摊人数校准失败]", event.demandId(), ex);
        }
    }
}
