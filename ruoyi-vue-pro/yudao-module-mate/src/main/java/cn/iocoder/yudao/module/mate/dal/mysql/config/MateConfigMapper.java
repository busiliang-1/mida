package cn.iocoder.yudao.module.mate.dal.mysql.config;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.mate.dal.dataobject.config.MateConfigDO;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface MateConfigMapper extends BaseMapperX<MateConfigDO> {

    default MateConfigDO selectByKey(String key) {
        return selectById(key);
    }

    default List<MateConfigDO> selectCursorList(String beforeKey, int size) {
        return selectList(new LambdaQueryWrapperX<MateConfigDO>()
                .gtIfPresent(MateConfigDO::getConfigKey, beforeKey)
                .orderByAsc(MateConfigDO::getConfigKey)
                .last("LIMIT " + (size + 1)));
    }

    @Insert("""
            INSERT INTO mate_config
                (config_key, config_value, remark, creator, create_time, updater, update_time, deleted)
            VALUES
                (#{configKey}, #{configValue}, #{remark}, #{operator}, NOW(), #{operator}, NOW(), 0)
            ON DUPLICATE KEY UPDATE
                config_value = VALUES(config_value),
                remark = VALUES(remark),
                updater = VALUES(updater),
                update_time = NOW(),
                deleted = 0
            """)
    int upsert(@Param("configKey") String configKey, @Param("configValue") String configValue,
               @Param("remark") String remark, @Param("operator") String operator);
}
