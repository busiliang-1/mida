package cn.iocoder.yudao.module.mate.controller.v1.admin;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.module.mate.dal.dataobject.auth.SysUserDO;
import cn.iocoder.yudao.module.mate.dal.mysql.auth.SysUserMapper;
import cn.iocoder.yudao.module.mate.framework.web.CursorPage;
import cn.iocoder.yudao.module.mate.framework.web.CursorResult;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.constraints.Size;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

/**
 * 后台用户查询接口。包路径 controller.v1.admin → 自动加 /admin-api 前缀，对外就是 /api/v1/admin/users。
 * 只读，不下发手机号/邮箱密文，避免后台页面把敏感字段带到浏览器。
 */
@Tag(name = "管理后台 - 平台用户")
@RestController
@RequestMapping("/api/v1/admin/users")
@Validated
public class AdminUserController {

    @Resource
    private SysUserMapper sysUserMapper;

    public record UserRespVO(Long userId, String nickname, String avatarUrl, Integer gender,
                             Integer schoolId, Integer authLevel, Integer creditScore, Integer status,
                             Boolean hasPassword, Boolean hasPayPassword, LocalDateTime createTime) {}

    @GetMapping("/page")
    @Operation(summary = "平台用户列表（游标，支持昵称模糊与状态筛选）")
    @PreAuthorize("@ss.hasPermission('mate:user:query')")
    public CommonResult<CursorResult<UserRespVO>> page(@RequestParam(required = false) String cursor,
                                                       @RequestParam(defaultValue = "20") Integer size,
                                                       @RequestParam(required = false) String keyword,
                                                       @RequestParam(required = false) Integer status) {
        int safeSize = Math.min(Math.max(size == null ? 20 : size, 1), 100);
        Long beforeUserId = (cursor == null || cursor.isBlank()) ? null : Long.valueOf(cursor);
        List<SysUserDO> rows = sysUserMapper.selectCursorList(keyword, status, beforeUserId, safeSize + 1);
        boolean hasMore = rows.size() > safeSize;
        if (hasMore) {
            rows = rows.subList(0, safeSize);
        }
        List<UserRespVO> list = rows.stream().map(AdminUserController::toRespVO).toList();
        String nextCursor = hasMore && !rows.isEmpty()
                ? String.valueOf(rows.get(rows.size() - 1).getUserId()) : null;
        return success(CursorResult.of(new CursorPage<>(list, nextCursor, hasMore)));
    }

    private static UserRespVO toRespVO(SysUserDO user) {
        return new UserRespVO(user.getUserId(), user.getNickname(), user.getAvatarUrl(), user.getGender(),
                user.getSchoolId(), user.getAuthLevel(), user.getCreditScore(), user.getStatus(),
                user.getPassword() != null, user.getPayPassword() != null, user.getCreateTime());
    }

    /** 后台编辑用户：只放昵称、等级、信用分、状态四个常用字段，手机号/密码一律不开放改 */
    public record UserUpdateReqVO(@Size(max = 32) String nickname, Integer authLevel,
                                  Integer creditScore, Integer status) {}

    @PutMapping("/{id}")
    @Operation(summary = "编辑用户（昵称 / 等级 / 信用分 / 状态）")
    @PreAuthorize("@ss.hasPermission('mate:user:update')")
    public CommonResult<Boolean> update(@PathVariable("id") Long id, @RequestBody UserUpdateReqVO reqVO) {
        SysUserDO user = sysUserMapper.selectById(id);
        if (user == null) {
            throw new cn.iocoder.yudao.framework.common.exception.ServiceException(1001001, "用户不存在");
        }
        SysUserDO patch = new SysUserDO();
        patch.setUserId(id);
        patch.setNickname(org.apache.commons.lang3.StringUtils.trimToNull(reqVO.nickname()));
        patch.setAuthLevel(reqVO.authLevel());
        patch.setCreditScore(reqVO.creditScore());
        patch.setStatus(reqVO.status());
        sysUserMapper.updateById(patch);
        return success(true);
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "删除用户（逻辑删除，历史内容保留但账号不可再登录）")
    @PreAuthorize("@ss.hasPermission('mate:user:delete')")
    public CommonResult<Boolean> delete(@PathVariable("id") Long id) {
        sysUserMapper.deleteById(id);
        return success(true);
    }
}
