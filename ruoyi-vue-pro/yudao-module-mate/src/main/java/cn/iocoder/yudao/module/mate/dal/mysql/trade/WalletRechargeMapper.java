package cn.iocoder.yudao.module.mate.dal.mysql.trade;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.mate.dal.dataobject.trade.WalletRechargeDO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface WalletRechargeMapper extends BaseMapperX<WalletRechargeDO> {

    default WalletRechargeDO selectByNo(String rechargeNo) {
        return selectOne(new LambdaQueryWrapperX<WalletRechargeDO>()
                .eq(WalletRechargeDO::getRechargeNo, rechargeNo));
    }

    /** 只有待支付能变已到账：并发下两侧都点支付也只有一次入账 */
    @Update("UPDATE wallet_recharge SET status = 1, pay_no = #{payNo}, paid_at = NOW(), update_time = NOW() "
            + "WHERE recharge_id = #{rechargeId} AND status = 0 AND deleted = b'0'")
    int markPaid(@Param("rechargeId") Long rechargeId, @Param("payNo") String payNo);
}
