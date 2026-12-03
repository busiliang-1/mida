package cn.iocoder.yudao.module.mate.service.notify;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONUtil;
import cn.iocoder.yudao.module.mate.dal.dataobject.im.NotifyRecordDO;
import cn.iocoder.yudao.module.mate.dal.mysql.im.NotifyRecordMapper;
import cn.iocoder.yudao.module.mate.framework.web.CursorPage;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 站内系统通知：举报处置结果、内容下架这类"平台动作"要回到用户端消息里，
 * 用户不打开 App 也留着记录，所以落在 notify_record 表，payload 存 JSON 文本。
 */
@Slf4j
@Service
public class NotificationService {

    private static final int MAX_PAGE_SIZE = 50;

    @Resource
    private NotifyRecordMapper notifyRecordMapper;

    /** 写一条系统通知（不推送，进消息列表看） */
    public void send(Long userId, String bizType, String title, String content, String bizRef) {
        if (userId == null) {
            return;
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("title", title);
        payload.put("content", content);
        if (StrUtil.isNotBlank(bizRef)) {
            payload.put("ref", bizRef);
        }
        try {
            notifyRecordMapper.insert(NotifyRecordDO.builder()
                    .userId(userId).level(3).bizType(bizType)
                    .payload(JSONUtil.toJsonStr(payload))
                    .sentAt(LocalDateTime.now()).readFlag(0).build());
        } catch (RuntimeException ex) {
            // 通知是附带动作，写失败不能影响主业务（比如举报处置本身已经提交）
            log.warn("[send][userId({}) bizType({}) 写通知失败]", userId, bizType, ex);
        }
    }

    public CursorPage<NotifyRecordDO> cursorPage(Long userId, String cursor, int size) {
        int pageSize = size <= 0 ? 10 : Math.min(size, MAX_PAGE_SIZE);
        Long beforeId = null;
        if (StrUtil.isNotBlank(cursor)) {
            try {
                beforeId = Long.valueOf(cursor);
            } catch (NumberFormatException ex) {
                beforeId = null;
            }
        }
        List<NotifyRecordDO> rows = notifyRecordMapper.selectList(
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<NotifyRecordDO>()
                        .eq(NotifyRecordDO::getUserId, userId)
                        .lt(beforeId != null, NotifyRecordDO::getId, beforeId)
                        .orderByDesc(NotifyRecordDO::getId)
                        .last("limit " + (pageSize + 1)));
        boolean hasMore = rows.size() > pageSize;
        if (hasMore) {
            rows = rows.subList(0, pageSize);
        }
        String nextCursor = hasMore ? String.valueOf(rows.get(rows.size() - 1).getId()) : null;
        return new CursorPage<>(rows, nextCursor, hasMore);
    }

    public Long countUnread(Long userId) {
        return notifyRecordMapper.countUnread(userId);
    }

    public void markRead(Long userId, Long id) {
        NotifyRecordDO record = notifyRecordMapper.selectById(id);
        if (record == null || !record.getUserId().equals(userId)) {
            return; // 别人的通知一律按不存在处理
        }
        if (record.getReadFlag() != null && record.getReadFlag() == 1) {
            return;
        }
        NotifyRecordDO update = new NotifyRecordDO();
        update.setId(id);
        update.setReadFlag(1);
        notifyRecordMapper.updateById(update);
    }

    public void markAllRead(Long userId) {
        NotifyRecordDO update = new NotifyRecordDO();
        update.setReadFlag(1);
        notifyRecordMapper.update(update,
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<NotifyRecordDO>()
                        .eq(NotifyRecordDO::getUserId, userId)
                        .eq(NotifyRecordDO::getReadFlag, 0));
    }
}
