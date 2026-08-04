package com.slimadmin.system.service;

import cn.dev33.satoken.stp.StpUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.slimadmin.auth.domain.SysUserEntity;
import com.slimadmin.auth.mapper.SysUserMapper;
import com.slimadmin.framework.exception.BusinessException;
import com.slimadmin.framework.notify.MessageDispatcher;
import com.slimadmin.framework.notify.MessageSendRequest;
import com.slimadmin.framework.web.PageResult;
import com.slimadmin.system.domain.SysNoticeEntity;
import com.slimadmin.system.domain.SysNoticeReadEntity;
import com.slimadmin.system.mapper.SysNoticeMapper;
import com.slimadmin.system.mapper.SysNoticeReadMapper;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * 通知公告与站内信业务服务
 */
@Service
@RequiredArgsConstructor
public class SysNoticeService {

    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final SysNoticeMapper noticeMapper;
    private final SysNoticeReadMapper noticeReadMapper;
    private final SysUserMapper userMapper;
    private final MessageDispatcher messageDispatcher;

    public record NoticeRecord(
            String id,
            String title,
            String noticeType,
            String content,
            String status,
            String targetScope,
            String targetIds,
            String publishTime,
            String createBy,
            String createTime
    ) {
        static NoticeRecord from(SysNoticeEntity e) {
            return new NoticeRecord(
                    e.getId(),
                    e.getTitle(),
                    e.getNoticeType() == null ? "1" : e.getNoticeType(),
                    e.getContent() == null ? "" : e.getContent(),
                    e.getStatus() == null ? "DRAFT" : e.getStatus(),
                    e.getTargetScope() == null ? "ALL" : e.getTargetScope(),
                    e.getTargetIds() == null ? "" : e.getTargetIds(),
                    e.getPublishTime() == null ? "" : e.getPublishTime().format(DT_FMT),
                    e.getCreateBy() == null ? "" : e.getCreateBy(),
                    e.getCreateTime() == null ? "" : e.getCreateTime().format(DT_FMT)
            );
        }
    }

    public record NoticeSaveRequest(
            String id,
            @NotBlank(message = "公告标题不能为空") String title,
            String noticeType,
            @NotBlank(message = "公告内容不能为空") String content,
            String targetScope,
            String targetIds,
            Boolean publishNow
    ) {}

    public record MyNoticeItem(
            String id,
            String title,
            String noticeType,
            String content,
            String publishTime,
            boolean read
    ) {}

    public record MyNoticeInbox(long unreadCount, List<MyNoticeItem> items) {}

    public PageResult<NoticeRecord> pageNotices(String title, String noticeType, String status, long pageNum, long pageSize) {
        LambdaQueryWrapper<SysNoticeEntity> qw = new LambdaQueryWrapper<SysNoticeEntity>()
                .like(title != null && !title.isBlank(), SysNoticeEntity::getTitle,
                        title == null ? null : title.trim())
                .eq(noticeType != null && !noticeType.isBlank(), SysNoticeEntity::getNoticeType, noticeType)
                .eq(status != null && !status.isBlank(), SysNoticeEntity::getStatus, status)
                .orderByDesc(SysNoticeEntity::getCreateTime);
        Page<SysNoticeEntity> page = noticeMapper.selectPage(new Page<>(pageNum, pageSize), qw);
        return PageResult.of(page.getTotal(), page.getCurrent(), page.getSize(),
                page.getRecords().stream().map(NoticeRecord::from).toList());
    }

    @Transactional(rollbackFor = Exception.class)
    public NoticeRecord saveNotice(NoticeSaveRequest req) {
        SysNoticeEntity entity = new SysNoticeEntity();
        entity.setTitle(req.title().trim());
        entity.setNoticeType(req.noticeType() == null || req.noticeType().isBlank() ? "1" : req.noticeType().trim());
        entity.setContent(req.content());
        entity.setTargetScope(req.targetScope() == null || req.targetScope().isBlank() ? "ALL" : req.targetScope().trim());
        entity.setTargetIds(req.targetIds() == null ? "" : req.targetIds().trim());
        if (Boolean.TRUE.equals(req.publishNow())) {
            entity.setStatus("PUBLISHED");
            entity.setPublishTime(LocalDateTime.now());
        } else {
            entity.setStatus("DRAFT");
        }
        noticeMapper.insert(entity);
        SysNoticeEntity saved = noticeMapper.selectById(entity.getId());
        if ("PUBLISHED".equals(saved.getStatus())) {
            dispatchNoticeToMessageCenter(saved);
        }
        return NoticeRecord.from(saved);
    }

    @Transactional(rollbackFor = Exception.class)
    public NoticeRecord updateNotice(NoticeSaveRequest req) {
        if (req.id() == null || req.id().isBlank()) {
            throw new BusinessException(400, "公告 ID 不能为空");
        }
        SysNoticeEntity existing = noticeMapper.selectById(req.id());
        if (existing == null) {
            throw new BusinessException(404, "公告不存在");
        }
        existing.setTitle(req.title().trim());
        if (req.noticeType() != null) existing.setNoticeType(req.noticeType().trim());
        existing.setContent(req.content());
        if (req.targetScope() != null) existing.setTargetScope(req.targetScope().trim());
        if (req.targetIds() != null) existing.setTargetIds(req.targetIds().trim());
        boolean newlyPublished = false;
        if (Boolean.TRUE.equals(req.publishNow()) && !"PUBLISHED".equals(existing.getStatus())) {
            existing.setStatus("PUBLISHED");
            existing.setPublishTime(LocalDateTime.now());
            newlyPublished = true;
        }
        noticeMapper.updateById(existing);
        SysNoticeEntity saved = noticeMapper.selectById(existing.getId());
        if (newlyPublished) {
            dispatchNoticeToMessageCenter(saved);
        }
        return NoticeRecord.from(saved);
    }

    @Transactional(rollbackFor = Exception.class)
    public void publish(String id) {
        SysNoticeEntity existing = noticeMapper.selectById(id);
        if (existing == null) {
            throw new BusinessException(404, "公告不存在");
        }
        existing.setStatus("PUBLISHED");
        existing.setPublishTime(LocalDateTime.now());
        noticeMapper.updateById(existing);
        dispatchNoticeToMessageCenter(existing);
    }

    @Transactional(rollbackFor = Exception.class)
    public void revoke(String id) {
        SysNoticeEntity existing = noticeMapper.selectById(id);
        if (existing == null) {
            throw new BusinessException(404, "公告不存在");
        }
        existing.setStatus("REVOKED");
        noticeMapper.updateById(existing);
    }

    @Transactional(rollbackFor = Exception.class)
    public void deleteNotice(String id) {
        noticeReadMapper.delete(new LambdaQueryWrapper<SysNoticeReadEntity>().eq(SysNoticeReadEntity::getNoticeId, id));
        noticeMapper.deleteById(id);
    }

    public MyNoticeInbox myNotices(int limit) {
        String userId = StpUtil.getLoginIdAsString();
        SysUserEntity user = userMapper.selectById(userId);
        String userOrgId = user == null ? "" : (user.getOrgId() == null ? "" : user.getOrgId());

        List<SysNoticeEntity> published = noticeMapper.selectList(
                new LambdaQueryWrapper<SysNoticeEntity>()
                        .eq(SysNoticeEntity::getStatus, "PUBLISHED")
                        .orderByDesc(SysNoticeEntity::getPublishTime)
        );
        List<SysNoticeReadEntity> reads = noticeReadMapper.selectList(
                new LambdaQueryWrapper<SysNoticeReadEntity>().eq(SysNoticeReadEntity::getUserId, userId)
        );
        Set<String> readIds = new HashSet<>();
        reads.forEach(r -> readIds.add(r.getNoticeId()));

        List<MyNoticeItem> visible = new ArrayList<>();
        long unread = 0;
        for (SysNoticeEntity n : published) {
            if (!isVisibleToUser(n, userId, userOrgId)) continue;
            boolean isRead = readIds.contains(n.getId());
            if (!isRead) unread++;
            if (visible.size() < Math.max(1, Math.min(limit, 50))) {
                visible.add(new MyNoticeItem(
                        n.getId(),
                        n.getTitle(),
                        n.getNoticeType() == null ? "1" : n.getNoticeType(),
                        n.getContent() == null ? "" : n.getContent(),
                        n.getPublishTime() == null ? "" : n.getPublishTime().format(DT_FMT),
                        isRead
                ));
            }
        }
        return new MyNoticeInbox(unread, visible);
    }

    @Transactional(rollbackFor = Exception.class)
    public void markRead(String id) {
        String userId = StpUtil.getLoginIdAsString();
        Long exists = noticeReadMapper.selectCount(
                new LambdaQueryWrapper<SysNoticeReadEntity>()
                        .eq(SysNoticeReadEntity::getNoticeId, id)
                        .eq(SysNoticeReadEntity::getUserId, userId)
        );
        if (exists == null || exists == 0) {
            noticeReadMapper.insert(new SysNoticeReadEntity(id, userId, LocalDateTime.now()));
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public void markAllRead() {
        String userId = StpUtil.getLoginIdAsString();
        MyNoticeInbox inbox = myNotices(50);
        LocalDateTime now = LocalDateTime.now();
        for (MyNoticeItem item : inbox.items()) {
            if (!item.read()) {
                noticeReadMapper.insert(new SysNoticeReadEntity(item.id(), userId, now));
            }
        }
    }

    private void dispatchNoticeToMessageCenter(SysNoticeEntity notice) {
        if (notice == null) {
            return;
        }
        String scope = notice.getTargetScope() == null ? "ALL" : notice.getTargetScope().trim();
        MessageSendRequest.Builder builder = MessageSendRequest.builder()
                .category(MessageSendRequest.CATEGORY_NOTICE)
                .level(MessageSendRequest.LEVEL_INFO)
                .title(notice.getTitle())
                .content(notice.getContent())
                .targetRoute("/sys/notice")
                .bizType("SYS_NOTICE")
                .bizId(notice.getId())
                .senderName("通知公告");

        if ("ALL".equalsIgnoreCase(scope) || scope.isBlank()) {
            builder.broadcastAll(true);
        } else if ("USER".equalsIgnoreCase(scope)) {
            List<String> ids = Arrays.stream((notice.getTargetIds() == null ? "" : notice.getTargetIds()).split(","))
                    .map(String::trim)
                    .filter(s -> !s.isBlank())
                    .toList();
            if (ids.isEmpty()) {
                return;
            }
            builder.recipientUserIds(ids);
        } else if ("ORG".equalsIgnoreCase(scope)) {
            List<String> orgIds = Arrays.stream((notice.getTargetIds() == null ? "" : notice.getTargetIds()).split(","))
                    .map(String::trim)
                    .filter(s -> !s.isBlank())
                    .toList();
            if (orgIds.isEmpty()) {
                return;
            }
            List<SysUserEntity> users = userMapper.selectList(
                    new LambdaQueryWrapper<SysUserEntity>()
                            .in(SysUserEntity::getOrgId, orgIds)
                            .eq(SysUserEntity::getDisabled, false)
            );
            List<String> userIds = users.stream().map(SysUserEntity::getId).toList();
            if (userIds.isEmpty()) {
                return;
            }
            builder.recipientUserIds(userIds);
        } else {
            builder.broadcastAll(true);
        }
        messageDispatcher.dispatchAfterCommit(builder.build());
    }

    private boolean isVisibleToUser(SysNoticeEntity n, String userId, String orgId) {
        String scope = n.getTargetScope();
        if (scope == null || scope.isBlank() || "ALL".equalsIgnoreCase(scope)) {
            return true;
        }
        String targets = n.getTargetIds() == null ? "" : n.getTargetIds();
        Set<String> idSet = new HashSet<>(Arrays.asList(targets.split(",")));
        if ("ORG".equalsIgnoreCase(scope)) {
            return !orgId.isBlank() && idSet.contains(orgId);
        }
        if ("USER".equalsIgnoreCase(scope)) {
            return idSet.contains(userId);
        }
        return true;
    }
}
