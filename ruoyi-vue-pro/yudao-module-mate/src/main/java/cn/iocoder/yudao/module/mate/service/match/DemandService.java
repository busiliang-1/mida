package cn.iocoder.yudao.module.mate.service.match;

import cn.iocoder.yudao.module.mate.dal.dataobject.match.MateDemandDO;
import cn.iocoder.yudao.module.mate.dal.dataobject.match.MateSignupDO;
import cn.iocoder.yudao.module.mate.framework.web.CursorPage;

import java.util.List;

/**
 * M2 搭子需求单 Service。
 */
public interface DemandService {

    Long createDemand(Long userId, MateDemandDO demand);

    MateDemandDO getDemand(Long demandId);

    /** 当前用户对该需求的报名状态 auditStatus；未报名返回 null */
    Integer mySignupStatus(Long userId, Long demandId);

    CursorPage<MateDemandDO> cursorPage(String cursor, int size, String cityCode, String activityType, Integer status);

    Long signup(Long userId, Long demandId, String message);

    /** 发起者审核报名，锁内重算人数触发成团。action=1通过2拒绝 */
    void reviewSignup(Long userId, Long demandId, Long signupId, Integer action);

    /** 发起者手动成团（未满员） */
    void manualFormation(Long userId, Long demandId);

    /** 成员退出需求：已通过人数回退，已成团则回招募中 */
    void quitDemand(Long userId, Long demandId);

    /** 后台下架需求（置已关闭） */
    void offDemand(Long demandId);

    List<MateSignupDO> listSignups(Long demandId);

    /** 发起者查看报名列表；其他成员不可见他人的报名留言 */
    List<MateSignupDO> listDemandSignups(Long userId, Long demandId);
}
