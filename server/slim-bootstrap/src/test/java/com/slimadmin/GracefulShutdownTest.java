package com.slimadmin;

import com.slimadmin.supervise.service.SuperviseSseBroker;
import org.junit.jupiter.api.Test;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * 优雅停机核心行为单元测试（SSE 长连接提前释放与幂等停机）
 */
class GracefulShutdownTest {

    @Test
    void shouldReleaseAllSseClientsOnContextClosedAndRejectNewSubscriptions() {
        SuperviseSseBroker broker = new SuperviseSseBroker();
        SseEmitter emitter = broker.subscribe("10001", "client-1");
        assertNotNull(emitter);
        assertEquals(1, broker.activeSubscribers());

        // 模拟容器关闭事件：在 Tomcat 排空之前立刻释放长连接
        broker.onContextClosed();
        assertEquals(0, broker.activeSubscribers());

        // 幂等重复触发 @PreDestroy 不会抛异常
        broker.shutdown();
        assertEquals(0, broker.activeSubscribers());

        // 停机阶段的新订阅不会再驻留活跃连接
        SseEmitter rejected = broker.subscribe("10001", "client-2");
        assertNotNull(rejected);
        assertEquals(0, broker.activeSubscribers());
    }
}
