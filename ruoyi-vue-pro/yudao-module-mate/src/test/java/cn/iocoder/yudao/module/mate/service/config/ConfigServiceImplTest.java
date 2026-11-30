package cn.iocoder.yudao.module.mate.service.config;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.mate.dal.dataobject.config.MateConfigDO;
import cn.iocoder.yudao.module.mate.dal.mysql.config.MateConfigMapper;
import cn.iocoder.yudao.module.mate.framework.web.CursorPage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static cn.iocoder.yudao.module.mate.enums.ErrorCodeConstants.PARAM_INVALID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class ConfigServiceImplTest {

    @Mock
    private MateConfigMapper configMapper;
    @InjectMocks
    private ConfigServiceImpl configService;

    @Test
    void updateConfigRejectsBlankKey() {
        ServiceException ex = assertThrows(ServiceException.class,
                () -> configService.updateConfig(" ", "v", null, 7L));

        assertEquals(PARAM_INVALID.getCode(), ex.getCode());
        verify(configMapper, never()).upsert(any(), any(), any(), any());
    }

    @Test
    void updateConfigRejectsOversizedKey() {
        ServiceException ex = assertThrows(ServiceException.class,
                () -> configService.updateConfig("k".repeat(65), "v", null, 7L));

        assertEquals(PARAM_INVALID.getCode(), ex.getCode());
    }

    @Test
    void updateConfigRejectsOversizedValue() {
        ServiceException ex = assertThrows(ServiceException.class,
                () -> configService.updateConfig("key", "v".repeat(2001), null, 7L));

        assertEquals(PARAM_INVALID.getCode(), ex.getCode());
    }

    @Test
    void updateConfigRejectsOversizedRemark() {
        ServiceException ex = assertThrows(ServiceException.class,
                () -> configService.updateConfig("key", "v", "r".repeat(201), 7L));

        assertEquals(PARAM_INVALID.getCode(), ex.getCode());
    }

    @Test
    void updateConfigUsesAtomicUpsert() {
        configService.updateConfig("risk.threshold", "80", "风险阈值", 7L);

        verify(configMapper).upsert("risk.threshold", "80", "风险阈值", "7");
    }

    @Test
    void cursorPageRejectsNonPositiveSize() {
        ServiceException ex = assertThrows(ServiceException.class,
                () -> configService.cursorPage(null, 0));

        assertEquals(PARAM_INVALID.getCode(), ex.getCode());
    }

    @Test
    void cursorPageClampsSize() {
        doReturn(List.of()).when(configMapper).selectCursorList(isNull(), eq(50));

        configService.cursorPage(null, 100);

        verify(configMapper).selectCursorList(isNull(), eq(50));
    }

    @Test
    void cursorPageReturnsNextKey() {
        doReturn(List.of(config("a"), config("b"))).when(configMapper)
                .selectCursorList(isNull(), eq(1));

        CursorPage<MateConfigDO> page = configService.cursorPage(null, 1);

        assertEquals(1, page.list().size());
        assertEquals("a", page.nextCursor());
        assertEquals(true, page.hasMore());
        verify(configMapper).selectCursorList(isNull(), eq(1));
    }

    private MateConfigDO config(String key) {
        return MateConfigDO.builder().configKey(key).configValue("v").build();
    }
}
