package cn.iocoder.yudao.module.mate.dal.mysql.config;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.module.mate.dal.dataobject.config.MateConfigDO;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface MateConfigMapper extends BaseMapperX<MateConfigDO> {

    default MateConfigDO selectByKey(String key) {
        return selectById(key);
    }
}
