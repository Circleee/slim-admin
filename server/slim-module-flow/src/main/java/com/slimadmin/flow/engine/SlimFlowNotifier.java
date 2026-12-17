package com.slimadmin.flow.engine;

import com.slimadmin.flow.domain.SlimFlowInstanceExtEntity;
import com.slimadmin.flow.model.FlowEventListener;
import com.slimadmin.flow.model.FlowEventListener.FlowEventContext;
import com.slimadmin.framework.notify.MessageDispatcher;
import com.slimadmin.framework.notify.MessageSendRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.*;

/**
 * 审批事件与站内信通知分发器
 */
@Slf4j
@ConditionalOnProperty(prefix = "warm-flow", name = "enabled", havingValue = "true")
@Component
@RequiredArgsConstructor
public class SlimFlowNotifier {

    private final ObjectProvider<MessageDispatcher> messageDispatcherProvider;
    private final List<FlowEventListener> eventListeners;

    public void notifyInboxAfterCommit(Collection<String> targetUserIds, String title, String content) {
        if (targetUserIds == null || targetUserIds.isEmpty()) return;
        MessageDispatcher dispatcher = messageDispatcherProvider.getIfAvailable();
        if (dispatcher == null) return;
        Set<String> unique = new LinkedHashSet<>();
        for (String uid : targetUserIds) {
            if (uid != null && !uid.isBlank() && !uid.startsWith("SYSTEM_")) {
                unique.add(uid.trim());
            }
        }
        if (unique.isEmpty()) return;

        try {
            dispatcher.dispatchAfterCommit(MessageSendRequest.builder()
                    .category(MessageSendRequest.CATEGORY_FLOW)
                    .level(MessageSendRequest.LEVEL_INFO)
                    .title(title)
                    .content(content)
                    .targetRoute("/flow/manage/instance")
                    .bizType("FLOW_TASK")
                    .senderName("流程管理")
                    .recipientUserIds(unique)
                    .build());
        } catch (Exception e) {
            log.warn("发送审批站内信失败: {}", e.getMessage());
        }
    }

    public void publishEvent(SlimFlowInstanceExtEntity insExt, String operatorId, String operatorName,
                             String nodeCode, String nodeName, String action, String comment,
                             Map<String, Object> variables) {
        if (eventListeners == null || eventListeners.isEmpty() || insExt == null) return;
        FlowEventContext ctx = new FlowEventContext(
                insExt.getInstanceId(),
                insExt.getInstanceNo(),
                insExt.getFlowCode(),
                insExt.getBizType(),
                insExt.getBizKey(),
                insExt.getBizRef(),
                insExt.getTitle(),
                operatorId,
                operatorName,
                nodeCode,
                nodeName,
                action,
                comment,
                variables == null ? Collections.emptyMap() : variables
        );
        for (FlowEventListener listener : eventListeners) {
            String target = listener.supportFlowCode();
            if (!"*".equals(target) && !Objects.equals(target, insExt.getFlowCode())) {
                continue;
            }
            switch (action) {
                case "START" -> listener.onStart(ctx);
                case "TASK_CREATED" -> listener.onTaskCreated(ctx);
                case "APPROVED" -> listener.onApproved(ctx);
                case "REJECTED" -> listener.onRejected(ctx);
                case "RETURNED" -> listener.onReturned(ctx);
                case "CANCELED" -> listener.onCanceled(ctx);
                case "TERMINATED" -> listener.onTerminated(ctx);
                default -> {}
            }
        }
    }
}
