package cn.iocoder.yudao.module.mate.controller.v1.notify;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.mate.dal.dataobject.im.NotifyRecordDO;
import cn.iocoder.yudao.module.mate.framework.auth.RequireAuthLevel;
import cn.iocoder.yudao.module.mate.framework.web.CursorResult;
import cn.iocoder.yudao.module.mate.service.notify.NotificationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;

/**
 * 用户端站内通知：举报处置结果、内容下架等平台动作的结果都从这里取。
 */
@Tag(name = "用户端 - 站内通知")
@RestController
@RequestMapping("/api/v1/notifications")
@Validated
public class AppNotificationController {

    @Resource
    private NotificationService notificationService;

    @GetMapping
    @Operation(summary = "我的通知（游标分页）")
    @RequireAuthLevel(1)
    public CommonResult<CursorResult<NotifyRecordDO>> page(@RequestParam(required = false) String cursor,
                                                           @RequestParam(defaultValue = "10") Integer size) {
        return success(CursorResult.of(
                notificationService.cursorPage(SecurityFrameworkUtils.getLoginUserId(), cursor, size)));
    }

    @GetMapping("/unread-count")
    @Operation(summary = "未读通知数")
    @RequireAuthLevel(1)
    public CommonResult<Long> unreadCount() {
        return success(notificationService.countUnread(SecurityFrameworkUtils.getLoginUserId()));
    }

    @PutMapping("/{id}/read")
    @Operation(summary = "标记单条已读")
    @RequireAuthLevel(1)
    public CommonResult<Boolean> markRead(@PathVariable("id") Long id) {
        notificationService.markRead(SecurityFrameworkUtils.getLoginUserId(), id);
        return success(true);
    }

    @PutMapping("/read-all")
    @Operation(summary = "全部标记已读")
    @RequireAuthLevel(1)
    public CommonResult<Boolean> markAllRead() {
        notificationService.markAllRead(SecurityFrameworkUtils.getLoginUserId());
        return success(true);
    }
}
