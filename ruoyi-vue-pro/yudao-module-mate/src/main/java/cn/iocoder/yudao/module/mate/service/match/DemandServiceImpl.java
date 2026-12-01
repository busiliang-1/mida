package cn.iocoder.yudao.module.mate.service.match;

import cn.iocoder.yudao.framework.idempotent.core.annotation.Idempotent;
import cn.iocoder.yudao.module.mate.dal.dataobject.auth.SysUserDO;
import cn.iocoder.yudao.module.mate.framework.web.CursorPage;
import cn.iocoder.yudao.module.mate.dal.dataobject.match.MateDemandDO;
import cn.iocoder.yudao.module.mate.dal.dataobject.match.MateSignupDO;
import cn.iocoder.yudao.module.mate.dal.mysql.auth.SysUserMapper;
import cn.iocoder.yudao.module.mate.dal.mysql.match.MateDemandMapper;
import cn.iocoder.yudao.module.mate.dal.mysql.match.MateSignupMapper;
import cn.iocoder.yudao.module.mate.enums.DemandStatusEnum;
import cn.iocoder.yudao.module.mate.event.DemandFormedEvent;
import jakarta.annotation.Resource;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.mate.enums.ErrorCodeConstants.*;

@Service
@Validated
public class DemandServiceImpl implements DemandService {

    @Resource
    private MateDemandMapper demandMapper;
    @Resource
    private MateSignupMapper signupMapper;
    @Resource
    private SysUserMapper sysUserMapper;
    @Resource
    private RedissonClient redissonClient;
    @Resource
    private ApplicationEventPublisher eventPublisher;

    /** 广场允许暴露的需求状态：招募中/已成团/进行中/已结束（审核中、已关闭、草稿不对外） */
    private static final Set<Integer> PUBLIC_STATUS = Set.of(
            DemandStatusEnum.RECRUITING.getStatus(), DemandStatusEnum.FORMED.getStatus(),
            DemandStatusEnum.ONGOING.getStatus(), DemandStatusEnum.FINISHED.getStatus());

    @Override
    @Idempotent(timeout = 10)
    public Long createDemand(Long userId, MateDemandDO demand) {
        if (demand.getTitle() == null || demand.getTitle().trim().isEmpty()
                || demand.getTitle().length() > 60) {
            throw exception(PARAM_INVALID);
        }
        if (demand.getActivityType() == null || demand.getActivityType().trim().isEmpty()) {
            throw exception(PARAM_INVALID);
        }
        if (demand.getLocationName() == null || demand.getLocationName().trim().isEmpty()
                || demand.getLocationName().length() > 120) {
            throw exception(PARAM_INVALID);
        }
        if (demand.getCityCode() == null || !demand.getCityCode().matches("\\d{6}")) {
            throw exception(PARAM_INVALID);
        }
        if (demand.getDescription() != null && demand.getDescription().length() > 1000) {
            throw exception(PARAM_INVALID);
        }
        if (demand.getNeedCount() == null || demand.getNeedCount() < 2 || demand.getNeedCount() > 20) {
            throw exception(PARAM_INVALID);
        }
        if (demand.getStartTime() == null || demand.getStartTime().isBefore(LocalDateTime.now().plusMinutes(10))) {
            throw exception(PARAM_INVALID);
        }
        if (demand.getEndTime() != null && !demand.getEndTime().isAfter(demand.getStartTime())) {
            throw exception(PARAM_INVALID);
        }
        if (demand.getGenderLimit() != null && (demand.getGenderLimit() < 0 || demand.getGenderLimit() > 2)) {
            throw exception(PARAM_INVALID);
        }
        if (demand.getAuthLimit() != null && (demand.getAuthLimit() < 1 || demand.getAuthLimit() > 4)) {
            throw exception(PARAM_INVALID);
        }
        if (demand.getFeeMode() != null && (demand.getFeeMode() < 0 || demand.getFeeMode() > 2)) {
            throw exception(PARAM_INVALID);
        }
        demand.setPublisherId(userId);
        demand.setJoinedCount(1);
        // 发布先进入审核中，A1 后台审核通过后才在广场可见
        demand.setStatus(DemandStatusEnum.AUDITING.getStatus());
        demandMapper.insert(demand);
        return demand.getDemandId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void reviewDemand(Long demandId, Integer action) {
        if (action == null || (action != 1 && action != 2)) {
            throw exception(PARAM_INVALID);
        }
        RLock lock = redissonClient.getLock("lock:demand:review:" + demandId);
        lock.lock();
        try {
            MateDemandDO demand = getDemand(demandId);
            if (demand.getStatus() == null || demand.getStatus() != DemandStatusEnum.AUDITING.getStatus()) {
                throw exception(DEMAND_STATUS_INVALID);
            }
            DemandStatusEnum target = action == 1 ? DemandStatusEnum.RECRUITING : DemandStatusEnum.CLOSED;
            if (!DemandStatusEnum.canTransition(demand.getStatus(), target.getStatus())) {
                throw exception(DEMAND_STATUS_INVALID);
            }
            MateDemandDO update = new MateDemandDO();
            update.setDemandId(demandId);
            update.setStatus(target.getStatus());
            demandMapper.updateById(update);
        } finally {
            lock.unlock();
        }
    }

    @Override
    public MateDemandDO getDemand(Long demandId) {
        MateDemandDO demand = demandMapper.selectById(demandId);
        if (demand == null) {
            throw exception(DEMAND_NOT_EXISTS);
        }
        return demand;
    }

    @Override
    public MateDemandDO getDemandForViewer(Long demandId, Long viewerId) {
        MateDemandDO demand = getDemand(demandId);
        if (viewerId != null && viewerId.equals(demand.getPublisherId())) {
            return demand;
        }
        Integer status = demand.getStatus();
        boolean publiclyVisible = status != null
                && (status == DemandStatusEnum.RECRUITING.getStatus()
                || status == DemandStatusEnum.FORMED.getStatus()
                || status == DemandStatusEnum.ONGOING.getStatus()
                || status == DemandStatusEnum.FINISHED.getStatus());
        if (!publiclyVisible) {
            // 审核中、已关闭、草稿对非发起者统一按“不存在”处理，避免泄露待审内容
            throw exception(DEMAND_NOT_EXISTS);
        }
        return demand;
    }

    @Override
    public CursorPage<MateDemandDO> cursorPage(String cursor, int size, String cityCode, String activityType, Integer status) {
        Long beforeId = (cursor == null || cursor.isBlank()) ? null : Long.valueOf(cursor);
        // 只放行公开状态：传审核中/已关闭/草稿一律降级为"仅招募中"，防止调用方绕过审核
        Integer safeStatus = (status == null || !PUBLIC_STATUS.contains(status))
                ? DemandStatusEnum.RECRUITING.getStatus() : status;
        List<MateDemandDO> rows = demandMapper.selectCursorList(beforeId, size, cityCode, activityType, safeStatus);
        boolean hasMore = rows.size() > size;
        if (hasMore) {
            rows = rows.subList(0, size);
        }
        String nextCursor = hasMore ? String.valueOf(rows.get(rows.size() - 1).getDemandId()) : null;
        return new CursorPage<>(rows, nextCursor, hasMore);
    }

    @Override
    @Idempotent(timeout = 10)
    @Transactional(rollbackFor = Exception.class)
    public Long signup(Long userId, Long demandId, String message) {
        MateDemandDO demand = getDemand(demandId);
        if (demand.getPublisherId().equals(userId)) {
            throw exception(PARAM_INVALID);
        }
        if (demand.getStatus() != DemandStatusEnum.RECRUITING.getStatus()) {
            throw exception(DEMAND_STATUS_INVALID);
        }
        if (demand.getJoinedCount() >= demand.getNeedCount()) {
            throw exception(DEMAND_FULL);
        }
        SysUserDO user = sysUserMapper.selectById(userId);
        if (user == null || user.getAuthLevel() < demand.getAuthLimit()) {
            throw exception(AUTH_LEVEL_INSUFFICIENT);
        }
        if (demand.getGenderLimit() != 0 && !demand.getGenderLimit().equals(user.getGender())) {
            throw exception(PARAM_INVALID);
        }
        if (signupMapper.selectByDemandAndUser(demandId, userId) != null) {
            throw exception(SIGNUP_DUPLICATE);
        }
        MateSignupDO signup = MateSignupDO.builder()
                .demandId(demandId).userId(userId).message(message)
                .auditStatus(0).creditSnapshot(user.getCreditScore())
                .build();
        signupMapper.insert(signup);
        return signup.getSignupId();
    }

    @Override
    public void reviewSignup(Long userId, Long demandId, Long signupId, Integer action) {
        if (action == null || (action != 1 && action != 2)) {
            throw exception(PARAM_INVALID);
        }
        MateDemandDO demand = getDemand(demandId);
        if (!demand.getPublisherId().equals(userId)) {
            throw exception(RESOURCE_OWNER_MISMATCH);
        }
        RLock lock = redissonClient.getLock("lock:signup:" + demandId);
        lock.lock();
        try {
            MateSignupDO signup = signupMapper.selectById(signupId);
            if (signup == null || !signup.getDemandId().equals(demandId)) {
                throw exception(SIGNUP_NOT_EXISTS);
            }
            if (action == 1) {
                // 锁内重读需求单，校验状态后重算已通过人数，防超卖
                MateDemandDO fresh = demandMapper.selectById(demandId);
                if (fresh.getStatus() != DemandStatusEnum.RECRUITING.getStatus()) {
                    throw exception(DEMAND_STATUS_INVALID);
                }
                MateSignupDO up = new MateSignupDO();
                up.setSignupId(signupId);
                up.setAuditStatus(1);
                signupMapper.updateById(up);
                long passed = signupMapper.selectPassedCount(demandId);
                int joined = (int) passed + 1; // +1 发布者本人（joinedCount 初始含发布者）
                MateDemandDO dup = new MateDemandDO();
                dup.setDemandId(demandId);
                dup.setJoinedCount(joined);
                if (joined >= fresh.getNeedCount()) {
                    if (!DemandStatusEnum.canTransition(fresh.getStatus(), DemandStatusEnum.FORMED.getStatus())) {
                        throw exception(DEMAND_STATUS_INVALID);
                    }
                    dup.setStatus(DemandStatusEnum.FORMED.getStatus());
                }
                demandMapper.updateById(dup);
                if (dup.getStatus() != null && dup.getStatus() == DemandStatusEnum.FORMED.getStatus()) {
                    eventPublisher.publishEvent(new DemandFormedEvent(demandId, fresh.getPublisherId(),
                            fresh.getNeedCount(), fresh.getFeeMode()));
                }
            } else {
                MateSignupDO up = new MateSignupDO();
                up.setSignupId(signupId);
                up.setAuditStatus(2);
                signupMapper.updateById(up);
            }
        } finally {
            lock.unlock();
        }
    }

    @Override
    public void manualFormation(Long userId, Long demandId) {
        MateDemandDO demand = getDemand(demandId);
        if (!demand.getPublisherId().equals(userId)) {
            throw exception(RESOURCE_OWNER_MISMATCH);
        }
        RLock lock = redissonClient.getLock("lock:signup:" + demandId);
        lock.lock();
        try {
            MateDemandDO fresh = demandMapper.selectById(demandId);
            if (!DemandStatusEnum.canTransition(fresh.getStatus(), DemandStatusEnum.FORMED.getStatus())) {
                throw exception(DEMAND_STATUS_INVALID);
            }
            MateDemandDO dup = new MateDemandDO();
            dup.setDemandId(demandId);
            dup.setStatus(DemandStatusEnum.FORMED.getStatus());
            demandMapper.updateById(dup);
            eventPublisher.publishEvent(new DemandFormedEvent(demandId, fresh.getPublisherId(),
                    fresh.getNeedCount(), fresh.getFeeMode()));
        } finally {
            lock.unlock();
        }
    }

    @Override
    public List<MateSignupDO> listSignupsForOwner(Long userId, Long demandId) {
        MateDemandDO demand = getDemand(demandId);
        if (!demand.getPublisherId().equals(userId)) {
            throw exception(RESOURCE_OWNER_MISMATCH);
        }
        return signupMapper.selectListByDemand(demandId);
    }

    @Override
    public List<MateSignupDO> listSignups(Long demandId) {
        return signupMapper.selectListByDemand(demandId);
    }
}
