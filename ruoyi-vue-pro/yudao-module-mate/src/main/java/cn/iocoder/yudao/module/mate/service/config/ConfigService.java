package cn.iocoder.yudao.module.mate.service.config;

import cn.iocoder.yudao.module.mate.dal.dataobject.config.MateConfigDO;
import cn.iocoder.yudao.module.mate.framework.web.CursorPage;

public interface ConfigService {

    CursorPage<MateConfigDO> cursorPage(String cursor, int size);

    void updateConfig(String key, String value, String remark, Long operatorId);
}
