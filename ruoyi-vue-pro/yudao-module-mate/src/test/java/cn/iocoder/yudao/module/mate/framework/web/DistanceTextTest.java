package cn.iocoder.yudao.module.mate.framework.web;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * 距离文案 / 档位判定表测试（缺陷 P1-3：名片与"附近的人"必须同一口径）。
 * 边界值按"含边界"约定：正好 1km 归 1km内，正好 3km 归 3km内，正好 10km 归 10km内。
 */
class DistanceTextTest {

    @Test
    @DisplayName("文案：不足 1km 用米，1km 以上保留一位小数，未知为 null")
    void ofFormat() {
        assertNull(DistanceText.of(null));
        assertEquals("0m", DistanceText.of(0.0));
        assertEquals("251m", DistanceText.of(0.2513));
        assertEquals("568m", DistanceText.of(0.5682));
        assertEquals("1.0km", DistanceText.of(1.0));
        assertEquals("1.1km", DistanceText.of(1.13));
        assertEquals("4.4km", DistanceText.of(4.42));
    }

    @Test
    @DisplayName("档位：1km内 / 3km内 / 10km内 / 10km以上（含边界）")
    void tierBoundaries() {
        assertNull(DistanceText.tier(null));
        assertEquals("1km内", DistanceText.tier(0.0));
        assertEquals("1km内", DistanceText.tier(0.999));
        assertEquals("1km内", DistanceText.tier(1.0));       // 边界归内档
        assertEquals("3km内", DistanceText.tier(1.001));
        assertEquals("3km内", DistanceText.tier(3.0));       // 边界归内档
        assertEquals("10km内", DistanceText.tier(3.001));
        assertEquals("10km内", DistanceText.tier(10.0));     // 边界归内档
        assertEquals("10km以上", DistanceText.tier(10.001));
        assertEquals("10km以上", DistanceText.tier(1200.0));
    }
}
