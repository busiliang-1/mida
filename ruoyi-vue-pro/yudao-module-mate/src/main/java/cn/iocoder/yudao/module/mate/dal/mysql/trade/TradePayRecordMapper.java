package cn.iocoder.yudao.module.mate.dal.mysql.trade;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.mate.dal.dataobject.trade.TradePayRecordDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface TradePayRecordMapper extends BaseMapperX<TradePayRecordDO> {

    default TradePayRecordDO selectByPayNo(String payNo) {
        return selectOne(new LambdaQueryWrapperX<TradePayRecordDO>()
                .eq(TradePayRecordDO::getPayNo, payNo));
    }

    /** 幂等键：一个业务订单只允许一条成功支付记录 */
    default TradePayRecordDO selectByOrderNo(String orderNo) {
        return selectOne(new LambdaQueryWrapperX<TradePayRecordDO>()
                .eq(TradePayRecordDO::getOrderNo, orderNo));
    }

    /** 支付记录列表：按 pay_id 倒序游标分页 */
    default List<TradePayRecordDO> selectMyRecords(Long userId, Long beforeId, int limit) {
        return selectListLimitN(new LambdaQueryWrapperX<TradePayRecordDO>()
                .eq(TradePayRecordDO::getUserId, userId)
                .ltIfPresent(TradePayRecordDO::getPayId, beforeId)
                .orderByDesc(TradePayRecordDO::getPayId), limit);
    }
}
