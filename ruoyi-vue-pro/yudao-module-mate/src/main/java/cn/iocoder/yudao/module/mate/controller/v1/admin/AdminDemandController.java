package cn.iocoder.yudao.module.mate.controller.v1.admin;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.mate.dal.dataobject.match.MateDemandDO;
import cn.iocoder.yudao.module.mate.dal.mysql.match.MateDemandMapper;
import cn.iocoder.yudao.module.mate.framework.web.CursorPage;
import cn.iocoder.yudao.module.mate.framework.web.CursorResult;
import cn.iocoder.yudao.module.mate.service.match.DemandService;
import cn.iocoder.yudao.module.mate.framework.security.RequireAdmin;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

/**
 * 后台需求单管理。/api/v1/admin/demands。
 */
@Tag(name = "管理后台 - 需求管理")
@RequireAdmin
@RestController
@RequestMapping("/api/v1/admin/demands")
@Validated
public class AdminDemandController {

    @Resource
    private MateDemandMapper demandMapper;
    @Resource
    private DemandService demandService;

    @GetMapping("/page")
    @Operation(summary = "需求队列(游标)")
    @PreAuthorize("@ss.hasPermission('mate:demand:query')")
    public CommonResult<CursorResult<MateDemandDO>> page(@RequestParam(required = false) String cursor,
                                                         @RequestParam(defaultValue = "10") Integer size,
                                                         @RequestParam(required = false) Integer status,
                                                         @RequestParam(required = false) String cityCode) {
        Long beforeId = (cursor == null || cursor.isBlank()) ? null : Long.valueOf(cursor);
        List<MateDemandDO> rows = demandMapper.selectCursorList(beforeId, size, cityCode, null, status);
        boolean hasMore = rows.size() > size;
        if (hasMore) rows = rows.subList(0, size);
        String next = hasMore ? String.valueOf(rows.get(rows.size() - 1).getDemandId()) : null;
        return success(CursorResult.of(new CursorPage<>(rows, next, hasMore)));
    }

    @PatchMapping("/{id}/off")
    @Operation(summary = "下架需求")
    @PreAuthorize("@ss.hasPermission('mate:demand:off')")
    public CommonResult<Boolean> off(@PathVariable("id") Long id) {
        demandService.offDemand(id);
        return success(true);
    }
}
