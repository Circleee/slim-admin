package com.slimadmin.system.service.notify;

import com.slimadmin.auth.domain.SysUserEntity;
import com.slimadmin.framework.notify.MessageSendRequest;
import com.slimadmin.system.domain.SysNotifyChannelEntity;

import java.util.List;

/**
 * 通知通道发送器扩展接口（站内信、通用回调等实现各自通道逻辑，便于后续插拔扩展）
 */
public interface NotifyChannelSender {

    String TYPE_IN_APP = "IN_APP";
    String TYPE_WEBHOOK = "WEBHOOK";

    record SendOutcome(boolean success, int deliveredCount, String errorMessage) {
        public static SendOutcome ok(int deliveredCount) {
            return new SendOutcome(true, deliveredCount, "");
        }

        public static SendOutcome fail(String errorMessage) {
            return new SendOutcome(false, 0, errorMessage == null ? "发送失败" : errorMessage);
        }
    }

    boolean supports(String channelType);

    SendOutcome send(SysNotifyChannelEntity channel, MessageSendRequest request, List<SysUserEntity> recipients);
}
