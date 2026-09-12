package com.slimadmin.flow.model;

import java.util.Map;

/**
 * 面向同仓业务模块的审批流事件回调 SPI
 * 业务模块注册 Spring Bean 实现本接口，即可按 flowCode 监听审批流生命周期事件。
 */
public interface FlowEventListener {

    /**
     * 监听的流程编码；返回 "*" 表示监听全部流程
     */
    String supportFlowCode();

    default void onStart(FlowEventContext ctx) {}

    default void onTaskCreated(FlowEventContext ctx) {}

    default void onApproved(FlowEventContext ctx) {}

    default void onRejected(FlowEventContext ctx) {}

    default void onReturned(FlowEventContext ctx) {}

    default void onCanceled(FlowEventContext ctx) {}

    default void onTerminated(FlowEventContext ctx) {}

    record FlowEventContext(
            Long instanceId,
            String instanceNo,
            String flowCode,
            String bizType,
            String bizKey,
            String bizRef,
            String title,
            String operatorId,
            String operatorName,
            String nodeCode,
            String nodeName,
            String action,
            String comment,
            Map<String, Object> variables
    ) {}
}
