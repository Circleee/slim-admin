package com.slimadmin.system.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.slimadmin.framework.web.PageResult;
import com.slimadmin.system.domain.SysNotifyLogEntity;
import com.slimadmin.system.mapper.SysNotifyLogMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * 通知发送日志查询与清理服务
 */
@Service
@RequiredArgsConstructor
public class SysNotifyLogService {

    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final SysNotifyLogMapper logMapper;

    public record NotifyLogRecord(
            String id,
            String channelCode,
            String channelName,
            String channelType,
            String category,
            String title,
            int recipientCount,
            String recipientSummary,
            String bizType,
            String bizId,
            String status,
            String errorMsg,
            long costMs,
            String createTime
    ) {
        static NotifyLogRecord from(SysNotifyLogEntity e) {
            return new NotifyLogRecord(
                    e.getId(),
                    e.getChannelCode() == null ? "" : e.getChannelCode(),
                    e.getChannelName() == null ? "" : e.getChannelName(),
                    e.getChannelType() == null ? "" : e.getChannelType(),
                    e.getCategory() == null ? "SYSTEM" : e.getCategory(),
                    e.getTitle() == null ? "" : e.getTitle(),
                    e.getRecipientCount() == null ? 0 : e.getRecipientCount(),
                    e.getRecipientSummary() == null ? "" : e.getRecipientSummary(),
                    e.getBizType() == null ? "" : e.getBizType(),
                    e.getBizId() == null ? "" : e.getBizId(),
                    e.getStatus() == null ? "SUCCESS" : e.getStatus(),
                    e.getErrorMsg() == null ? "" : e.getErrorMsg(),
                    e.getCostMs() == null ? 0L : e.getCostMs(),
                    e.getCreateTime() == null ? "" : e.getCreateTime().format(DT_FMT)
            );
        }
    }

    public PageResult<NotifyLogRecord> pageLogs(
            String keyword,
            String channelCode,
            String category,
            String status,
            long pageNum,
            long pageSize
    ) {
        LambdaQueryWrapper<SysNotifyLogEntity> qw = new LambdaQueryWrapper<SysNotifyLogEntity>()
                .eq(channelCode != null && !channelCode.isBlank(), SysNotifyLogEntity::getChannelCode,
                        channelCode == null ? null : channelCode.trim())
                .eq(category != null && !category.isBlank(), SysNotifyLogEntity::getCategory,
                        category == null ? null : category.trim().toUpperCase(Locale.ROOT))
                .eq(status != null && !status.isBlank(), SysNotifyLogEntity::getStatus,
                        status == null ? null : status.trim().toUpperCase(Locale.ROOT));
        if (keyword != null && !keyword.isBlank()) {
            String kw = keyword.trim();
            qw.and(w -> w.like(SysNotifyLogEntity::getTitle, kw)
                    .or()
                    .like(SysNotifyLogEntity::getRecipientSummary, kw));
        }
        qw.orderByDesc(SysNotifyLogEntity::getCreateTime);
        Page<SysNotifyLogEntity> page = logMapper.selectPage(new Page<>(pageNum, pageSize), qw);
        return PageResult.of(
                page.getTotal(),
                page.getCurrent(),
                page.getSize(),
                page.getRecords().stream().map(NotifyLogRecord::from).toList()
        );
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteLog(String id) {
        if (id != null && !id.isBlank()) {
            logMapper.deleteById(id);
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public void cleanLogs(String status) {
        LambdaQueryWrapper<SysNotifyLogEntity> qw = new LambdaQueryWrapper<>();
        if (status != null && !status.isBlank()) {
            qw.eq(SysNotifyLogEntity::getStatus, status.trim().toUpperCase(Locale.ROOT));
        }
        logMapper.delete(qw);
    }
}
