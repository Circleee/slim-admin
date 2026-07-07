package com.slimadmin.framework.notify;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * 统一消息发送请求模型（供各业务模块通过 SPI 向消息中心投递站内信与扩展通道消息）
 */
public record MessageSendRequest(
        String category,
        String level,
        String title,
        String content,
        String targetRoute,
        String bizType,
        String bizId,
        String senderName,
        Set<String> recipientUserIds,
        boolean broadcastAll,
        Set<String> channelCodes
) {

    public static final String CATEGORY_SYSTEM = "SYSTEM";
    public static final String CATEGORY_NOTICE = "NOTICE";
    public static final String CATEGORY_FLOW = "FLOW";
    public static final String CATEGORY_SUPERVISE = "SUPERVISE";

    public static final String LEVEL_INFO = "INFO";
    public static final String LEVEL_WARN = "WARN";
    public static final String LEVEL_URGENT = "URGENT";

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {
        private String category = CATEGORY_SYSTEM;
        private String level = LEVEL_INFO;
        private String title = "";
        private String content = "";
        private String targetRoute = "";
        private String bizType = "";
        private String bizId = "";
        private String senderName = "系统消息";
        private Set<String> recipientUserIds = new LinkedHashSet<>();
        private boolean broadcastAll = false;
        private Set<String> channelCodes = new LinkedHashSet<>();

        public Builder category(String category) {
            if (category != null && !category.isBlank()) {
                this.category = category.trim();
            }
            return this;
        }

        public Builder level(String level) {
            if (level != null && !level.isBlank()) {
                this.level = level.trim();
            }
            return this;
        }

        public Builder title(String title) {
            this.title = title == null ? "" : title.trim();
            return this;
        }

        public Builder content(String content) {
            this.content = content == null ? "" : content;
            return this;
        }

        public Builder targetRoute(String targetRoute) {
            this.targetRoute = targetRoute == null ? "" : targetRoute.trim();
            return this;
        }

        public Builder bizType(String bizType) {
            this.bizType = bizType == null ? "" : bizType.trim();
            return this;
        }

        public Builder bizId(String bizId) {
            this.bizId = bizId == null ? "" : bizId.trim();
            return this;
        }

        public Builder senderName(String senderName) {
            if (senderName != null && !senderName.isBlank()) {
                this.senderName = senderName.trim();
            }
            return this;
        }

        public Builder recipientUserIds(Collection<String> userIds) {
            this.recipientUserIds = new LinkedHashSet<>();
            if (userIds != null) {
                for (String uid : userIds) {
                    if (uid != null && !uid.isBlank() && !uid.startsWith("SYSTEM_")) {
                        this.recipientUserIds.add(uid.trim());
                    }
                }
            }
            return this;
        }

        public Builder broadcastAll(boolean broadcastAll) {
            this.broadcastAll = broadcastAll;
            return this;
        }

        public Builder channelCodes(Collection<String> codes) {
            this.channelCodes = new LinkedHashSet<>();
            if (codes != null) {
                for (String c : codes) {
                    if (c != null && !c.isBlank()) {
                        this.channelCodes.add(c.trim());
                    }
                }
            }
            return this;
        }

        public MessageSendRequest build() {
            return new MessageSendRequest(
                    category,
                    level,
                    title,
                    content,
                    targetRoute,
                    bizType,
                    bizId,
                    senderName,
                    Collections.unmodifiableSet(new LinkedHashSet<>(recipientUserIds)),
                    broadcastAll,
                    Collections.unmodifiableSet(new LinkedHashSet<>(channelCodes))
            );
        }
    }
}
