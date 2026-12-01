package cn.iocoder.yudao.module.mate.controller.v1.user;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.mate.framework.auth.RequireAuthLevel;
import cn.iocoder.yudao.module.mate.service.match.MatchService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

/**
 * 附近的人（前端使用 /nearby/users 路径）。
 * 与 /matches/nearby 的差别：这里不传经纬度，服务端用"我上次上报的定位"当圆心。
 */
@Tag(name = "用户端 - 附近的人")
@RestController
@RequestMapping("/api/v1/nearby")
@Validated
public class AppNearbyController {

    @Resource
    private MatchService matchService;

    public record NearbyVO(List<Item> list, String nextCursor, boolean hasMore) {
    }

    public record Item(Long userId, String nickname, String avatarUrl, Integer authLevel, Integer schoolId,
                       Integer gender, Double distanceKm, String distance) {
    }

    @GetMapping("/users")
    @Operation(summary = "附近的人（以我上次上报的定位为中心）")
    @RequireAuthLevel(2)
    public CommonResult<NearbyVO> nearbyUsers(@RequestParam(required = false) String cityCode,
                                              @RequestParam(required = false) Double radius,
                                              @RequestParam(required = false) Integer gender,
                                              @RequestParam(required = false) String cursor,
                                              @RequestParam(required = false, defaultValue = "10") Integer size) {
        // 半径按"公里"入参：前端传的是 3000/10000 这类米值，这里统一换算，避免 10000 公里搜全国
        Double radiusKm = radius == null ? null : (radius > 100 ? radius / 1000.0 : radius);
        List<Item> rows = matchService.nearbySelf(getLoginUserId(), cityCode, radiusKm, gender).stream()
                .map(n -> new Item(n.userId(), n.nickname(), n.avatarUrl(), n.authLevel(), n.schoolId(),
                        n.gender(), n.distanceKm(), formatDistance(n.distanceKm())))
                .toList();
        // 附近列表是 Redis 排序结果，不支持稳定游标：一次最多 50 条，返回即全量
        return success(new NearbyVO(rows, null, false));
    }

    private String formatDistance(Double km) {
        if (km == null) {
            return "";
        }
        if (km < 1) {
            return Math.round(km * 1000) + "m";
        }
        return String.format("%.1fkm", km);
    }
}
