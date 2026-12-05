package cn.iocoder.yudao.module.mate.controller.v1.report;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.mate.framework.auth.RequireAuthLevel;
import cn.iocoder.yudao.module.mate.service.risk.ReportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

@Tag(name = "用户端 - 举报")
@RestController
@RequestMapping("/api/v1/reports")
@Validated
public class AppReportController {

    @Resource
    private ReportService reportService;

    /**
     * reason 取值 1-5（前端当前只用 1-4）；targetType 取值 1-6。
     * 两者都是 tinyint 列，不做范围校验时传 999 会撞 MySQL 越界错误直接 500（B-12）。
     */
    public record ReportReqVO(@NotNull @Min(1) @Max(6) Integer targetType, @NotNull Long targetId,
                              @NotNull @Min(1) @Max(5) Integer reason, String evidenceRef) {}

    @PostMapping
    @Operation(summary = "提交举报")
    @RequireAuthLevel(2)
    public CommonResult<Long> create(@Valid @RequestBody ReportReqVO reqVO) {
        return success(reportService.createReport(SecurityFrameworkUtils.getLoginUserId(),
                reqVO.targetType(), reqVO.targetId(), reqVO.reason(), reqVO.evidenceRef()));
    }
}
