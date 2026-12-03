package cn.iocoder.yudao.module.mate.dal.mysql.trade;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;

/**
 * 会员套餐运营配置读取。
 * 数据来自系统参数表 infra_config（后台「运营配置」页写入），按规划不能直接依赖 infra 模块，
 * 所以在本模块只读这几个固定 key，不引入跨模块 import。
 */
@Mapper
public interface MemberPlanConfigMapper {

    @Select("SELECT config_key AS configKey, value AS configValue FROM infra_config "
            + "WHERE config_key IN ('mate.member.plan.monthly', 'mate.member.plan.quarterly', 'mate.member.plan.annual') "
            + "AND deleted = b'0'")
    List<Map<String, Object>> selectPlanConfigs();
}
