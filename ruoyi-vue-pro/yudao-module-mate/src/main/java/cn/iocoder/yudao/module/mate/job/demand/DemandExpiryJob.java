package cn.iocoder.yudao.module.mate.job.demand;

import cn.iocoder.yudao.module.mate.service.match.DemandService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * M2 需求单到期提醒 + 到期关闭。
 * <p>
 * 每 10 分钟扫一次：
 * 1) 距开始时间不足 6 小时、还没拼满的需求 → 给发起人写一条提醒（remind_flag 保证只提醒一次）；
 * 2) 已过开始时间仍在招募的需求 → 置为已过期，不再出现在广场，也不再接受报名。
 */
@Slf4j
@Component
public class DemandExpiryJob {

    @Resource
    private DemandService demandService;

    @Scheduled(cron = "0 */10 * * * ?")
    public void scan() {
        int handled = demandService.scanExpiredDemands();
        if (handled > 0) {
            log.info("[scanExpiredDemands][本次提醒/关闭 {} 条]", handled);
        }
    }
}
