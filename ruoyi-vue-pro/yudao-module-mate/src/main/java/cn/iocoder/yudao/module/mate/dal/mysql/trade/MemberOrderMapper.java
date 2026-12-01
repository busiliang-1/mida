package cn.iocoder.yudao.module.mate.dal.mysql.trade;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.mate.dal.dataobject.trade.MemberOrderDO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface MemberOrderMapper extends BaseMapperX<MemberOrderDO> {

    default MemberOrderDO selectByNo(String orderNo) {
        return selectOne(new LambdaQueryWrapperX<MemberOrderDO>()
                .eq(MemberOrderDO::getOrderNo, orderNo));
    }

    /** 当前生效的会员订单（续费基准取它未过期的 expire_at） */
    default MemberOrderDO selectLatestActive(Long userId, LocalDateTime now) {
        return selectFirstOne(new LambdaQueryWrapperX<MemberOrderDO>()
                .eq(MemberOrderDO::getUserId, userId)
                .eq(MemberOrderDO::getOrderType, 1)
                .eq(MemberOrderDO::getStatus, 2)
                .gt(MemberOrderDO::getExpireAt, now)
                .orderByDesc(MemberOrderDO::getExpireAt));
    }

    /** 对账用：取时段内已生效的订单（本地侧账本） */
    default List<MemberOrderDO> selectPaidBetween(LocalDateTime from, LocalDateTime to) {
        return selectList(new LambdaQueryWrapperX<MemberOrderDO>()
                .eq(MemberOrderDO::getStatus, 2)
                .ge(MemberOrderDO::getPaidAt, from)
                .lt(MemberOrderDO::getPaidAt, to));
    }

    /** 我的订单：按 order_id 倒序游标（雪花 ID 单调递增） */
    default List<MemberOrderDO> selectByUser(Long userId, Long beforeId, int limit) {
        return selectListLimitN(new LambdaQueryWrapperX<MemberOrderDO>()
                .eq(MemberOrderDO::getUserId, userId)
                .lt(beforeId != null, MemberOrderDO::getOrderId, beforeId)
                .orderByDesc(MemberOrderDO::getOrderId), limit);
    }

    /** 定时任务扫描候选：待支付且已过截止时间 */
    default List<MemberOrderDO> selectTimeoutCandidates(LocalDateTime now, int limit) {
        return selectListLimitN(new LambdaQueryWrapperX<MemberOrderDO>()
                .eq(MemberOrderDO::getStatus, 0)
                .isNotNull(MemberOrderDO::getPayDeadline)
                .lt(MemberOrderDO::getPayDeadline, now)
                .orderByAsc(MemberOrderDO::getOrderId), limit);
    }

    /** 超时置 5 已失效；CAS 保证不会覆盖已支付成功的订单 */
    @Update("UPDATE member_order SET status = 5, update_time = NOW() "
            + "WHERE order_id = #{orderId} AND status = 0 AND deleted = b'0'")
    int closeTimeout(@Param("orderId") Long orderId);

    /** 支付成功：0待支付 -> 2已生效，0 行即已处理过 */
    @Update("UPDATE member_order SET status = 2, pay_no = #{payNo}, paid_amount = #{amount}, "
            + "paid_at = NOW(), expire_at = #{expireAt}, update_time = NOW() "
            + "WHERE order_id = #{orderId} AND status = 0 AND deleted = b'0'")
    int markPaid(@Param("orderId") Long orderId, @Param("payNo") String payNo,
                 @Param("amount") java.math.BigDecimal amount,
                 @Param("expireAt") LocalDateTime expireAt);
}
