package cn.iocoder.yudao.module.mate.controller.v1.admin;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.mate.dal.dataobject.config.MateConfigDO;
import cn.iocoder.yudao.module.mate.framework.security.RequireAdmin;
import cn.iocoder.yudao.module.mate.framework.web.CursorPage;
import cn.iocoder.yudao.module.mate.service.config.ConfigService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

/**
 * 后台运营配置。/api/v1/admin/configs。
 */
@Tag(name = "管理后台 - 运营配置")
@RequireAdmin
@RestController
@RequestMapping("/api/v1/admin/configs")
@Validated
public class AdminConfigController {

    @Resource
    private ConfigService configService;

    public record ConfigReqVO(@NotBlank @Size(max = 2000) String value, @Size(max = 200) String remark) {}

    @GetMapping
    @Operation(summary = "配置列表")
    @PreAuthorize("@ss.hasPermission('mate:config:query')")
    public CommonResult<CursorPage<MateConfigDO>> list(
            @RequestParam(required = false) String cursor,
            @RequestParam(defaultValue = "10") Integer size) {
        return success(configService.cursorPage(cursor, size));
    }

    @PutMapping("/{key}")
    @Operation(summary = "更新配置")
    @PreAuthorize("@ss.hasPermission('mate:config:update')")
    public CommonResult<Boolean> update(@PathVariable("key") String key, @Valid @RequestBody ConfigReqVO reqVO) {
        configService.updateConfig(key, reqVO.value(), reqVO.remark(), SecurityFrameworkUtils.getLoginUserId());
        return success(true);
    }
}
