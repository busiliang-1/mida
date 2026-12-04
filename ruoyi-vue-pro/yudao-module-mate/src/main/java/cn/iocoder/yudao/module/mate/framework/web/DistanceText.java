package cn.iocoder.yudao.module.mate.framework.web;

import java.util.Locale;

/**
 * 距离展示格式化。
 *
 * <p><b>为什么抽出来：</b>"附近的人"和"他人名片"是两个接口，但必须给出同一个距离口径。
 * 之前名片不返回距离，前端只能退回 mock，于是同一个用户在两处显示 1.2km / 4.4km
 * （缺陷 P1-3 的根因）。格式规则只留一份，避免两边各写一套再次漂移。</p>
 *
 * <p>档位取自契约 V3 的距离档：{@code 1km内 / 3km内 / 10km内 / 10km以上}。</p>
 */
public final class DistanceText {

    private DistanceText() {
    }

    /**
     * 展示文案：不足 1km 用米（整数），1km 以上保留一位小数。
     *
     * @param km 距离（公里），未知传 null
     * @return 如 {@code 251m} / {@code 1.1km}；未知返回 null（前端显示"附近"）
     */
    public static String of(Double km) {
        if (km == null) {
            return null;
        }
        if (km < 1) {
            return Math.round(km * 1000) + "m";
        }
        return String.format(Locale.ROOT, "%.1fkm", km);
    }

    /**
     * 距离档位（含边界：正好 1km 归入"1km内"）。
     *
     * @param km 距离（公里），未知传 null
     * @return {@code 1km内 / 3km内 / 10km内 / 10km以上}；未知返回 null
     */
    public static String tier(Double km) {
        if (km == null) {
            return null;
        }
        if (km <= 1) {
            return "1km内";
        }
        if (km <= 3) {
            return "3km内";
        }
        if (km <= 10) {
            return "10km内";
        }
        return "10km以上";
    }
}
