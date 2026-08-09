package com.slimadmin.system.service.notify;

import com.slimadmin.auth.domain.SysUserEntity;
import com.slimadmin.framework.notify.MessageSendRequest;
import com.slimadmin.system.domain.SysNotifyChannelEntity;
import com.slimadmin.system.domain.SysUserMessageEntity;
import com.slimadmin.system.mapper.SysUserMessageMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 站内信通道发送器：按接收人逐条落库至个人消息箱
 */
@Component
@RequiredArgsConstructor
public class InAppChannelSender implements NotifyChannelSender {

    private final SysUserMessageMapper userMessageMapper;

    @Override
    public boolean supports(String channelType) {
        return TYPE_IN_APP.equalsIgnoreCase(channelType);
    }

    @Override
    public SendOutcome send(SysNotifyChannelEntity channel, MessageSendRequest request, List<SysUserEntity> recipients) {
        if (recipients == null || recipients.isEmpty()) {
            return SendOutcome.ok(0);
        }
        LocalDateTime now = LocalDateTime.now();
        int count = 0;
        for (SysUserEntity user : recipients) {
            if (user == null || user.getId() == null || user.getId().isBlank()) {
                continue;
            }
            SysUserMessageEntity msg = new SysUserMessageEntity();
            msg.setUserId(user.getId());
            msg.setCategory(request.category());
            msg.setLevel(request.level());
            msg.setTitle(request.title());
            msg.setContent(request.content());
            msg.setBizType(request.bizType());
            msg.setBizId(request.bizId());
            msg.setTargetRoute(request.targetRoute());
            msg.setSenderName(request.senderName());
            msg.setIsRead(false);
            msg.setCreateTime(now);
            userMessageMapper.insert(msg);
            count++;
        }
        return SendOutcome.ok(count);
    }
}
