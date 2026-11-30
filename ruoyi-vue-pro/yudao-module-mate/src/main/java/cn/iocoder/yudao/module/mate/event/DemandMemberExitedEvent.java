package cn.iocoder.yudao.module.mate.event;

/**
 * 需求成员退出事实。M2 只发布事实，M3/M4 分别同步群成员与分摊人数。
 */
public record DemandMemberExitedEvent(Long demandId, Long userId, Integer memberCount) {
}
