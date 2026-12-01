package cn.iocoder.yudao.module.mate.controller.v1.admin;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.mate.framework.security.RequireAdmin;
import cn.iocoder.yudao.module.mate.framework.web.CursorResult;
import cn.iocoder.yudao.module.mate.service.user.UserAdminService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

/**
 * 后台 C 端用户管理（#73/#74）。/api/v1/admin/users。
 */
@Tag(name = "管理后台 - 用户管理")
@RequireAdmin
@RestController
@RequestMapping("/api/v1/admin/users")
@Validated
public class AdminUserController {

    @Resource
    private UserAdminService userAdminService;

    public record StatusReqVO(@NotNull Integer status) {}

    @GetMapping
    @Operation(summary = "用户管理队列(游标,脱敏)")
    @PreAuthorize("@ss.hasPermission('mate:user:query')")
    public CommonResult<CursorResult<UserAdminService.UserItem>> page(
            @RequestParam(required = false) String cursor,
            @RequestParam(defaultValue = "10") Integer size,
            @RequestParam(required = false) Integer status) {
        return success(CursorResult.of(userAdminService.cursorPage(cursor, size, status)));
    }

    @PatchMapping("/{id}/status")
    @Operation(summary = "用户封禁/解封(0正常1限制2封禁)")
    @PreAuthorize("@ss.hasPermission('mate:user:update')")
    public CommonResult<Boolean> updateStatus(@PathVariable("id") Long id,
                                              @Valid @RequestBody StatusReqVO reqVO) {
        userAdminService.updateStatus(id, reqVO.status());
        return success(true);
    }
}
