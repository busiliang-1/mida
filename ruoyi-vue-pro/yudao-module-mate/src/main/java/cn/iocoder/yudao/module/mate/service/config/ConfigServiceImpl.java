package cn.iocoder.yudao.module.mate.service.config;

import cn.iocoder.yudao.module.mate.dal.dataobject.config.MateConfigDO;
import cn.iocoder.yudao.module.mate.dal.mysql.config.MateConfigMapper;
import cn.iocoder.yudao.module.mate.framework.web.CursorPage;
import cn.hutool.core.util.StrUtil;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.mate.enums.ErrorCodeConstants.PARAM_INVALID;

@Service("mateConfigService")
public class ConfigServiceImpl implements ConfigService {

    private static final int MAX_PAGE_SIZE = 50;
    private static final int MAX_KEY_LENGTH = 64;
    private static final int MAX_VALUE_LENGTH = 2000;
    private static final int MAX_REMARK_LENGTH = 200;

    @Resource
    private MateConfigMapper mateConfigMapper;

    @Override
    public CursorPage<MateConfigDO> cursorPage(String cursor, int size) {
        if (size <= 0) {
            throw exception(PARAM_INVALID);
        }
        int pageSize = Math.min(size, MAX_PAGE_SIZE);
        String beforeKey = StrUtil.isBlank(cursor) ? null : cursor;
        if (beforeKey != null && beforeKey.length() > MAX_KEY_LENGTH) {
            throw exception(PARAM_INVALID);
        }
        List<MateConfigDO> rows = mateConfigMapper.selectCursorList(beforeKey, pageSize);
        boolean hasMore = rows.size() > pageSize;
        if (hasMore) {
            rows = rows.subList(0, pageSize);
        }
        String nextCursor = hasMore ? rows.get(rows.size() - 1).getConfigKey() : null;
        return new CursorPage<>(rows, nextCursor, hasMore);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateConfig(String key, String value, String remark, Long operatorId) {
        if (StrUtil.isBlank(key) || key.length() > MAX_KEY_LENGTH
                || StrUtil.isBlank(value) || value.length() > MAX_VALUE_LENGTH
                || (remark != null && remark.length() > MAX_REMARK_LENGTH)) {
            throw exception(PARAM_INVALID);
        }
        String operator = operatorId == null ? "system" : String.valueOf(operatorId);
        mateConfigMapper.upsert(key, value, remark, operator);
    }
}
