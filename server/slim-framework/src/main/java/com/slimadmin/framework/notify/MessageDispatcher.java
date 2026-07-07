package com.slimadmin.framework.notify;

/**
 * 统一消息分发 SPI（由系统底座提供实现，业务模块仅依赖此接口即可发送站内信与扩展通道通知）
 */
public interface MessageDispatcher {

    /**
     * 立即执行消息分发
     */
    void dispatch(MessageSendRequest request);

    /**
     * 若当前处于数据库事务中，则延迟至事务提交后再分发；否则立即分发
     */
    void dispatchAfterCommit(MessageSendRequest request);
}
