package cn.iocoder.yudao.module.mate.controller.v1.admin;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.mate.dal.dataobject.config.MateConfigDO;
import cn.iocoder.yudao.module.mate.dal.mysql.config.MateConfigMapper;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

/**
 * 后台运营配置。/api/v1/admin/configs。
 */
@Tag(name = "管理后台 - 运营配置")
@RestController
@RequestMapping("/api/v1/admin/configs")
@Validated
public class AdminConfigController {

    @Resource
    private MateConfigMapper mateConfigMapper;

    public record ConfigReqVO(@NotBlank String value, String remark) {}

    @GetMapping
    @Operation(summary = "配置列表")
    @PreAuthorize("@ss.hasPermission('mate:config:query')")
    public CommonResult<List<MateConfigDO>> list() {
        return success(mateConfigMapper.selectList());
    }

    @PutMapping("/{key}")
    @Operation(summary = "更新配置")
    @PreAuthorize("@ss.hasPermission('mate:config:update')")
    public CommonResult<Boolean> update(@PathVariable("key") String key, @Valid @RequestBody ConfigReqVO reqVO) {
        MateConfigDO existing = mateConfigMapper.selectByKey(key);
        if (existing == null) {
            mateConfigMapper.insert(MateConfigDO.builder().configKey(key).configValue(reqVO.value()).remark(reqVO.remark()).build());
        } else {
            MateConfigDO up = new MateConfigDO();
            up.setConfigKey(key);
            up.setConfigValue(reqVO.value());
            up.setRemark(reqVO.remark());
            mateConfigMapper.updateById(up);
        }
        return success(true);
    }
}
