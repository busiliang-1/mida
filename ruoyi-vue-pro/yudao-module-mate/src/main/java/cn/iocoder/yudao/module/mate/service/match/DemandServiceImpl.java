package cn.iocoder.yudao.module.mate.service.match;

import cn.iocoder.yudao.module.mate.dal.dataobject.auth.SysUserDO;
import cn.iocoder.yudao.module.mate.dal.dataobject.match.MateDemandDO;
import cn.iocoder.yudao.module.mate.dal.dataobject.match.MateSignupDO;
import cn.iocoder.yudao.module.mate.dal.mysql.auth.SysUserMapper;
import cn.iocoder.yudao.module.mate.dal.mysql.match.MateDemandMapper;
import cn.iocoder.yudao.module.mate.dal.mysql.match.MateSignupMapper;
import cn.iocoder.yudao.module.mate.enums.DemandStatusEnum;
import cn.iocoder.yudao.module.mate.event.DemandFormedEvent;
import cn.iocoder.yudao.module.mate.event.DemandMemberExitedEvent;
import cn.iocoder.yudao.module.mate.framework.idempotent.ApiIdempotent;
import cn.iocoder.yudao.module.mate.framework.web.CursorPage;
import jakarta.annotation.Resource;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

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

    @Override
    @ApiIdempotent(timeout = 600)
    @Transactional(rollbackFor = Exception.class)
    public Long createDemand(Long userId, MateDemandDO demand) {
        if (demand.getNeedCount() == null || demand.getNeedCount() < 2 || demand.getNeedCount() > 20) {
            throw exception(PARAM_INVALID);
        }
        if (demand.getStartTime() == null || demand.getStartTime().isBefore(LocalDateTime.now().plusMinutes(10))) {
            throw exception(PARAM_INVALID);
        }
        demand.setPublisherId(userId);
        demand.setJoinedCount(1);
        // 一期内容审核(M6)接入后改为 AUDITING→审核通过→RECRUITING；当前先自动通过便于闭环
        demand.setStatus(DemandStatusEnum.RECRUITING.getStatus());
        demandMapper.insert(demand);
        return demand.getDemandId();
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
    public Integer mySignupStatus(Long userId, Long demandId) {
        if (userId == null) {
            return null;
        }
        MateSignupDO signup = signupMapper.selectByDemandAndUser(demandId, userId);
        return signup == null ? null : signup.getAuditStatus();
    }

    @Override
    public CursorPage<MateDemandDO> cursorPage(String cursor, int size, String cityCode, String activityType, Integer status) {
        if (size <= 0) {
            throw exception(PARAM_INVALID);
        }
        int pageSize = Math.min(size, 50);
        Long beforeId = null;
        if (cursor != null && !cursor.isBlank()) {
            try {
                beforeId = Long.valueOf(cursor);
            } catch (NumberFormatException ex) {
                throw exception(PARAM_INVALID);
            }
            if (beforeId <= 0) {
                throw exception(PARAM_INVALID);
            }
        }
        List<MateDemandDO> rows = demandMapper.selectCursorList(beforeId, pageSize, cityCode, activityType, status);
        boolean hasMore = rows.size() > pageSize;
        if (hasMore) {
            rows = rows.subList(0, pageSize);
        }
        String nextCursor = hasMore ? String.valueOf(rows.get(rows.size() - 1).getDemandId()) : null;
        return new CursorPage<>(rows, nextCursor, hasMore);
    }

    @Override
    @ApiIdempotent(timeout = 600)
    @Transactional(rollbackFor = Exception.class)
    public Long signup(Long userId, Long demandId, String message) {
        MateDemandDO demand = getDemand(demandId);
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
    @Transactional(rollbackFor = Exception.class)
    public void reviewSignup(Long userId, Long demandId, Long signupId, Integer action) {
        if (!Integer.valueOf(1).equals(action) && !Integer.valueOf(2).equals(action)) {
            throw exception(PARAM_INVALID);
        }
        MateDemandDO demand = getDemand(demandId);
        if (!Objects.equals(demand.getPublisherId(), userId)) {
            throw exception(RESOURCE_OWNER_MISMATCH);
        }
        RLock lock = redissonClient.getLock("lock:signup:" + demandId);
        lock.lock();
        try {
            MateSignupDO signup = signupMapper.selectById(signupId);
            if (signup == null || !Objects.equals(signup.getDemandId(), demandId)) {
                throw exception(SIGNUP_NOT_EXISTS);
            }
            if (!Integer.valueOf(0).equals(signup.getAuditStatus())) {
                throw exception(RESOURCE_STATUS_INVALID);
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
                            fresh.getNeedCount(), joined, fresh.getFeeMode()));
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
    @Transactional(rollbackFor = Exception.class)
    public void manualFormation(Long userId, Long demandId) {
        MateDemandDO demand = getDemand(demandId);
        if (!Objects.equals(demand.getPublisherId(), userId)) {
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
            int joinedCount = signupMapper.selectPassedCount(demandId).intValue() + 1;
            eventPublisher.publishEvent(new DemandFormedEvent(demandId, fresh.getPublisherId(),
                    fresh.getNeedCount(), joinedCount, fresh.getFeeMode()));
        } finally {
            lock.unlock();
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void quitDemand(Long userId, Long demandId) {
        MateDemandDO demand = getDemand(demandId);
        if (Objects.equals(demand.getPublisherId(), userId)) {
            throw exception(RESOURCE_OWNER_MISMATCH); // 发布者不能退出自己的需求
        }
        if (!Integer.valueOf(DemandStatusEnum.RECRUITING.getStatus()).equals(demand.getStatus())
                && !Integer.valueOf(DemandStatusEnum.FORMED.getStatus()).equals(demand.getStatus())) {
            throw exception(DEMAND_STATUS_INVALID);
        }
        RLock lock = redissonClient.getLock("lock:signup:" + demandId);
        lock.lock();
        try {
            MateSignupDO signup = signupMapper.selectByDemandAndUser(demandId, userId);
            if (signup == null || !Integer.valueOf(1).equals(signup.getAuditStatus())) {
                throw exception(SIGNUP_NOT_EXISTS); // 仅已通过成员可退出
            }
            MateSignupDO up = new MateSignupDO();
            up.setSignupId(signup.getSignupId());
            up.setAuditStatus(3); // 退出
            signupMapper.updateById(up);
            long passed = signupMapper.selectPassedCount(demandId);
            MateDemandDO dup = new MateDemandDO();
            dup.setDemandId(demandId);
            dup.setJoinedCount((int) passed + 1);
            // 已成团有人退出 → 候补自动补位；无候补则回招募中
            MateDemandDO fresh = demandMapper.selectById(demandId);
            if (Integer.valueOf(DemandStatusEnum.FORMED.getStatus()).equals(fresh.getStatus())) {
                MateSignupDO pending = signupMapper.selectFirstPending(demandId);
                if (pending != null) {
                    MateSignupDO approve = new MateSignupDO();
                    approve.setSignupId(pending.getSignupId());
                    approve.setAuditStatus(1);
                    signupMapper.updateById(approve);
                    int newJoined = signupMapper.selectPassedCount(demandId).intValue() + 1;
                    dup.setJoinedCount(newJoined);
                    if (newJoined >= fresh.getNeedCount()) {
                        // 候补补满：保持已成团。先发退出事件再发成团事件，M3 先移人再加人
                        dup.setStatus(DemandStatusEnum.FORMED.getStatus());
                        demandMapper.updateById(dup);
                        eventPublisher.publishEvent(new DemandMemberExitedEvent(demandId, userId, newJoined));
                        eventPublisher.publishEvent(new DemandFormedEvent(demandId, fresh.getPublisherId(),
                                fresh.getNeedCount(), newJoined, fresh.getFeeMode()));
                        return;
                    }
                }
                if (!DemandStatusEnum.canTransition(fresh.getStatus(), DemandStatusEnum.RECRUITING.getStatus())) {
                    throw exception(DEMAND_STATUS_INVALID);
                }
                dup.setStatus(DemandStatusEnum.RECRUITING.getStatus());
            }
            demandMapper.updateById(dup);
            eventPublisher.publishEvent(new DemandMemberExitedEvent(demandId, userId, dup.getJoinedCount()));
        } finally {
            lock.unlock();
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void offDemand(Long demandId) {
        getDemand(demandId);
        RLock lock = redissonClient.getLock("lock:signup:" + demandId);
        lock.lock();
        try {
            MateDemandDO fresh = demandMapper.selectById(demandId);
            if (fresh == null) {
                throw exception(DEMAND_NOT_EXISTS);
            }
            if (!DemandStatusEnum.canTransition(fresh.getStatus(), DemandStatusEnum.CLOSED.getStatus())) {
                throw exception(DEMAND_STATUS_INVALID);
            }
            MateDemandDO dup = new MateDemandDO();
            dup.setDemandId(demandId);
            dup.setStatus(DemandStatusEnum.CLOSED.getStatus());
            demandMapper.updateById(dup);
        } finally {
            lock.unlock();
        }
    }

    @Override
    public List<MateSignupDO> listSignups(Long demandId) {
        return signupMapper.selectListByDemand(demandId);
    }

    @Override
    public List<MateSignupDO> listDemandSignups(Long userId, Long demandId) {
        MateDemandDO demand = getDemand(demandId);
        if (!Objects.equals(demand.getPublisherId(), userId)) {
            throw exception(RESOURCE_OWNER_MISMATCH);
        }
        return signupMapper.selectListByDemand(demandId);
    }
}
