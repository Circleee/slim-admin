package com.slimadmin.system.service;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.slimadmin.framework.exception.BusinessException;
import com.slimadmin.framework.web.PageResult;
import com.slimadmin.system.domain.SysUserMessageEntity;
import com.slimadmin.system.mapper.SysUserMessageMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 个人站内信箱业务服务
 */
@Service
@RequiredArgsConstructor
public class SysUserMessageService {

    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final SysUserMessageMapper userMessageMapper;

    public record UserMessageRecord(
            String id,
            String category,
            String level,
            String title,
            String content,
            String bizType,
            String bizId,
            String targetRoute,
            String senderName,
            boolean read,
            String readTime,
            String createTime
    ) {
        static UserMessageRecord from(SysUserMessageEntity e) {
            return new UserMessageRecord(
                    e.getId(),
                    e.getCategory() == null ? "SYSTEM" : e.getCategory(),
                    e.getLevel() == null ? "INFO" : e.getLevel(),
                    e.getTitle() == null ? "" : e.getTitle(),
                    e.getContent() == null ? "" : e.getContent(),
                    e.getBizType() == null ? "" : e.getBizType(),
                    e.getBizId() == null ? "" : e.getBizId(),
                    e.getTargetRoute() == null ? "" : e.getTargetRoute(),
                    e.getSenderName() == null ? "系统消息" : e.getSenderName(),
                    Boolean.TRUE.equals(e.getIsRead()),
                    e.getReadTime() == null ? "" : e.getReadTime().format(DT_FMT),
                    e.getCreateTime() == null ? "" : e.getCreateTime().format(DT_FMT)
            );
        }
    }

    public record MessageInboxSummary(
            long unreadCount,
            Map<String, Long> categoryUnread,
            List<UserMessageRecord> recentItems
    ) {}

    public MessageInboxSummary getMySummary(int limit) {
        String userId = StpUtil.getLoginIdAsString();
        int safeLimit = Math.max(1, Math.min(limit, 50));

        List<SysUserMessageEntity> unreadRows = userMessageMapper.selectList(
                new LambdaQueryWrapper<SysUserMessageEntity>()
                        .select(SysUserMessageEntity::getId, SysUserMessageEntity::getCategory)
                        .eq(SysUserMessageEntity::getUserId, userId)
                        .eq(SysUserMessageEntity::getIsRead, false)
        );
        Map<String, Long> categoryUnread = new LinkedHashMap<>();
        categoryUnread.put("FLOW", 0L);
        categoryUnread.put("SUPERVISE", 0L);
        categoryUnread.put("NOTICE", 0L);
        categoryUnread.put("SYSTEM", 0L);
        for (SysUserMessageEntity row : unreadRows) {
            String cat = row.getCategory() == null ? "SYSTEM" : row.getCategory();
            categoryUnread.put(cat, categoryUnread.getOrDefault(cat, 0L) + 1L);
        }

        Page<SysUserMessageEntity> recentPage = userMessageMapper.selectPage(
                new Page<>(1, safeLimit),
                new LambdaQueryWrapper<SysUserMessageEntity>()
                        .eq(SysUserMessageEntity::getUserId, userId)
                        .orderByAsc(SysUserMessageEntity::getIsRead)
                        .orderByDesc(SysUserMessageEntity::getCreateTime)
        );
        List<UserMessageRecord> items = recentPage.getRecords().stream()
                .map(UserMessageRecord::from)
                .toList();
        return new MessageInboxSummary(unreadRows.size(), categoryUnread, items);
    }

    public PageResult<UserMessageRecord> pageMyMessages(
            String category,
            String readStatus,
            String keyword,
            long pageNum,
            long pageSize
    ) {
        String userId = StpUtil.getLoginIdAsString();
        LambdaQueryWrapper<SysUserMessageEntity> qw = new LambdaQueryWrapper<SysUserMessageEntity>()
                .eq(SysUserMessageEntity::getUserId, userId);
        if (category != null && !category.isBlank() && !"ALL".equalsIgnoreCase(category)) {
            qw.eq(SysUserMessageEntity::getCategory, category.trim().toUpperCase());
        }
        if ("UNREAD".equalsIgnoreCase(readStatus)) {
            qw.eq(SysUserMessageEntity::getIsRead, false);
        } else if ("READ".equalsIgnoreCase(readStatus)) {
            qw.eq(SysUserMessageEntity::getIsRead, true);
        }
        if (keyword != null && !keyword.isBlank()) {
            String kw = keyword.trim();
            qw.and(w -> w.like(SysUserMessageEntity::getTitle, kw)
                    .or()
                    .like(SysUserMessageEntity::getContent, kw));
        }
        qw.orderByDesc(SysUserMessageEntity::getCreateTime);
        Page<SysUserMessageEntity> page = userMessageMapper.selectPage(new Page<>(pageNum, pageSize), qw);
        return PageResult.of(
                page.getTotal(),
                page.getCurrent(),
                page.getSize(),
                page.getRecords().stream().map(UserMessageRecord::from).toList()
        );
    }

    @Transactional(rollbackFor = Exception.class)
    public void markRead(String id) {
        if (id == null || id.isBlank()) {
            throw new BusinessException(400, "消息编号不能为空");
        }
        String userId = StpUtil.getLoginIdAsString();
        userMessageMapper.update(null, new LambdaUpdateWrapper<SysUserMessageEntity>()
                .eq(SysUserMessageEntity::getId, id)
                .eq(SysUserMessageEntity::getUserId, userId)
                .eq(SysUserMessageEntity::getIsRead, false)
                .set(SysUserMessageEntity::getIsRead, true)
                .set(SysUserMessageEntity::getReadTime, LocalDateTime.now()));
    }

    @Transactional(rollbackFor = Exception.class)
    public void markBatchRead(List<String> ids) {
        if (ids == null || ids.isEmpty()) {
            return;
        }
        String userId = StpUtil.getLoginIdAsString();
        userMessageMapper.update(null, new LambdaUpdateWrapper<SysUserMessageEntity>()
                .in(SysUserMessageEntity::getId, ids)
                .eq(SysUserMessageEntity::getUserId, userId)
                .eq(SysUserMessageEntity::getIsRead, false)
                .set(SysUserMessageEntity::getIsRead, true)
                .set(SysUserMessageEntity::getReadTime, LocalDateTime.now()));
    }

    @Transactional(rollbackFor = Exception.class)
    public void markAllRead(String category) {
        String userId = StpUtil.getLoginIdAsString();
        LambdaUpdateWrapper<SysUserMessageEntity> uw = new LambdaUpdateWrapper<SysUserMessageEntity>()
                .eq(SysUserMessageEntity::getUserId, userId)
                .eq(SysUserMessageEntity::getIsRead, false);
        if (category != null && !category.isBlank() && !"ALL".equalsIgnoreCase(category)) {
            uw.eq(SysUserMessageEntity::getCategory, category.trim().toUpperCase());
        }
        uw.set(SysUserMessageEntity::getIsRead, true)
                .set(SysUserMessageEntity::getReadTime, LocalDateTime.now());
        userMessageMapper.update(null, uw);
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteMyMessage(String id) {
        if (id == null || id.isBlank()) {
            return;
        }
        String userId = StpUtil.getLoginIdAsString();
        userMessageMapper.delete(new LambdaQueryWrapper<SysUserMessageEntity>()
                .eq(SysUserMessageEntity::getId, id)
                .eq(SysUserMessageEntity::getUserId, userId));
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteBatch(List<String> ids) {
        if (ids == null || ids.isEmpty()) {
            return;
        }
        String userId = StpUtil.getLoginIdAsString();
        userMessageMapper.delete(new LambdaQueryWrapper<SysUserMessageEntity>()
                .in(SysUserMessageEntity::getId, ids)
                .eq(SysUserMessageEntity::getUserId, userId));
    }

    @Transactional(rollbackFor = Exception.class)
    public void clearReadMessages() {
        String userId = StpUtil.getLoginIdAsString();
        userMessageMapper.delete(new LambdaQueryWrapper<SysUserMessageEntity>()
                .eq(SysUserMessageEntity::getUserId, userId)
                .eq(SysUserMessageEntity::getIsRead, true));
    }
}
