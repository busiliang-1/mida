package cn.iocoder.yudao.module.mate.service.match;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.mate.dal.dataobject.match.MateDemandDO;
import cn.iocoder.yudao.module.mate.dal.dataobject.match.MateSignupDO;

import java.util.List;

/**
 * M2 搭子需求单 Service。
 */
public interface DemandService {

    Long createDemand(Long userId, MateDemandDO demand);

    MateDemandDO getDemand(Long demandId);

    /**
     * 用户端查看详情：审核中、已关闭、草稿只允许发起者本人查看；
     * 其他人只能查看已进入广场/已成团/进行中/已结束的需求。
     */
    MateDemandDO getDemandForViewer(Long demandId, Long viewerId);

    /** 后台审核需求：action=1 通过(招募中) / 2 驳回(关闭) */
    void reviewDemand(Long demandId, Integer action);

    /**
     * 用户端需求广场：只返回招募中的需求，不允许调用方指定状态。
     */
    PageResult<MateDemandDO> pagePublicDemand(PageParam pageParam, String cityCode, String activityType);

    PageResult<MateDemandDO> pageDemand(PageParam pageParam, String cityCode, String activityType, Integer status);

    Long signup(Long userId, Long demandId, String message);

    /** 发起者审核报名，锁内重算人数触发成团。action=1通过2拒绝 */
    void reviewSignup(Long userId, Long demandId, Long signupId, Integer action);

    /** 发起者手动成团（未满员） */
    void manualFormation(Long userId, Long demandId);

    /** 发起者查看报名列表，非发起者不可查看 */
    List<MateSignupDO> listSignupsForOwner(Long userId, Long demandId);

    /** 内部服务使用，不做用户归属校验 */
    List<MateSignupDO> listSignups(Long demandId);
}
