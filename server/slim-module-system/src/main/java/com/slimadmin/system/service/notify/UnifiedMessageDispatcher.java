package com.slimadmin.system.service.notify;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.slimadmin.auth.domain.SysUserEntity;
import com.slimadmin.auth.mapper.SysUserMapper;
import com.slimadmin.framework.notify.MessageDispatcher;
import com.slimadmin.framework.notify.MessageSendRequest;
import com.slimadmin.system.domain.SysNotifyChannelEntity;
import com.slimadmin.system.domain.SysNotifyLogEntity;
import com.slimadmin.system.mapper.SysNotifyChannelMapper;
import com.slimadmin.system.mapper.SysNotifyLogMapper;
import com.slimadmin.system.service.notify.NotifyChannelSender.SendOutcome;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 统一消息分发器实现：解析接收人、路由已启用通道并落库发送日志
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class UnifiedMessageDispatcher implements MessageDispatcher {

    private final SysUserMapper userMapper;
    private final SysNotifyChannelMapper channelMapper;
    private final SysNotifyLogMapper logMapper;
    private final List<NotifyChannelSender> senders;

    @Override
    public void dispatch(MessageSendRequest request) {
        if (request == null || request.title() == null || request.title().isBlank()) {
            return;
        }
        List<SysUserEntity> recipients = resolveRecipients(request);
        if (recipients.isEmpty()) {
            return;
        }
        List<SysNotifyChannelEntity> channels = resolveChannels(request.channelCodes());
        if (channels.isEmpty()) {
            return;
        }
        String summary = buildRecipientSummary(recipients);
        for (SysNotifyChannelEntity channel : channels) {
            dispatchToChannel(channel, request, recipients, summary);
        }
    }

    @Override
    public void dispatchAfterCommit(MessageSendRequest request) {
        if (request == null) {
            return;
        }
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    dispatch(request);
                }
            });
        } else {
            dispatch(request);
        }
    }

    public SendOutcome dispatchSingleChannel(SysNotifyChannelEntity channel, MessageSendRequest request) {
        List<SysUserEntity> recipients = resolveRecipients(request);
        String summary = buildRecipientSummary(recipients);
        return dispatchToChannel(channel, request, recipients, summary);
    }

    private SendOutcome dispatchToChannel(
            SysNotifyChannelEntity channel,
            MessageSendRequest request,
            List<SysUserEntity> recipients,
            String recipientSummary
    ) {
        long start = System.currentTimeMillis();
        SendOutcome outcome;
        try {
            NotifyChannelSender sender = findSender(channel.getChannelType());
            if (sender == null) {
                outcome = SendOutcome.fail("不支持的通道类型：" + channel.getChannelType());
            } else {
                outcome = sender.send(channel, request, recipients);
            }
        } catch (Exception e) {
            log.warn("消息发送异常：channel={}, err={}", channel.getChannelCode(), e.getMessage());
            outcome = SendOutcome.fail(e.getMessage());
        }
        long costMs = Math.max(0L, System.currentTimeMillis() - start);
        recordLog(channel, request, recipients.size(), recipientSummary, outcome, costMs);
        return outcome;
    }

    private NotifyChannelSender findSender(String channelType) {
        if (channelType == null || channelType.isBlank()) {
            return null;
        }
        for (NotifyChannelSender sender : senders) {
            if (sender.supports(channelType)) {
                return sender;
            }
        }
        return null;
    }

    private List<SysNotifyChannelEntity> resolveChannels(Set<String> channelCodes) {
        LambdaQueryWrapper<SysNotifyChannelEntity> qw = new LambdaQueryWrapper<SysNotifyChannelEntity>()
                .eq(SysNotifyChannelEntity::getEnabled, true);
        if (channelCodes != null && !channelCodes.isEmpty()) {
            qw.in(SysNotifyChannelEntity::getChannelCode, channelCodes);
        } else {
            qw.eq(SysNotifyChannelEntity::getIsDefault, true);
        }
        qw.orderByDesc(SysNotifyChannelEntity::getBuiltin).orderByAsc(SysNotifyChannelEntity::getCreateTime);
        return channelMapper.selectList(qw);
    }

    private List<SysUserEntity> resolveRecipients(MessageSendRequest request) {
        if (request.broadcastAll()) {
            return userMapper.selectList(
                    new LambdaQueryWrapper<SysUserEntity>()
                            .eq(SysUserEntity::getDisabled, false)
            );
        }
        Set<String> ids = request.recipientUserIds();
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        List<SysUserEntity> found = userMapper.selectList(
                new LambdaQueryWrapper<SysUserEntity>()
                        .in(SysUserEntity::getId, ids)
                        .eq(SysUserEntity::getDisabled, false)
        );
        Map<String, SysUserEntity> dedup = new LinkedHashMap<>();
        for (SysUserEntity u : found) {
            dedup.put(u.getId(), u);
        }
        return new ArrayList<>(dedup.values());
    }

    private String buildRecipientSummary(List<SysUserEntity> recipients) {
        if (recipients == null || recipients.isEmpty()) {
            return "";
        }
        List<String> names = new ArrayList<>();
        int maxShow = Math.min(recipients.size(), 5);
        for (int i = 0; i < maxShow; i++) {
            SysUserEntity u = recipients.get(i);
            String label = u.getRealName() != null && !u.getRealName().isBlank() ? u.getRealName() : u.getUsername();
            names.add(label);
        }
        String joined = String.join("、", names);
        if (recipients.size() > maxShow) {
            joined += " 等 " + recipients.size() + " 人";
        }
        return joined.length() > 480 ? joined.substring(0, 480) : joined;
    }

    private void recordLog(
            SysNotifyChannelEntity channel,
            MessageSendRequest request,
            int recipientCount,
            String recipientSummary,
            SendOutcome outcome,
            long costMs
    ) {
        try {
            SysNotifyLogEntity logEntity = new SysNotifyLogEntity();
            logEntity.setChannelCode(channel.getChannelCode());
            logEntity.setChannelName(channel.getChannelName());
            logEntity.setChannelType(channel.getChannelType());
            logEntity.setCategory(request.category());
            logEntity.setTitle(truncate(request.title(), 250));
            logEntity.setRecipientCount(recipientCount);
            logEntity.setRecipientSummary(recipientSummary);
            logEntity.setBizType(truncate(request.bizType(), 60));
            logEntity.setBizId(truncate(request.bizId(), 60));
            logEntity.setStatus(outcome.success() ? "SUCCESS" : "FAILED");
            logEntity.setErrorMsg(truncate(outcome.errorMessage(), 480));
            logEntity.setCostMs(costMs);
            logEntity.setCreateTime(LocalDateTime.now());
            logMapper.insert(logEntity);
        } catch (Exception e) {
            log.warn("写入通知发送日志失败：{}", e.getMessage());
        }
    }

    private String truncate(String val, int maxLen) {
        if (val == null) {
            return "";
        }
        return val.length() <= maxLen ? val : val.substring(0, maxLen);
    }
}
