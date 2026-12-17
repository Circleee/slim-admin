package com.slimadmin.supervise.service;

import org.junit.jupiter.api.Test;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class SuperviseSseBrokerTest {

    @Test
    void subscribeShouldCapConnectionsPerUserAndShutdownCleanly() {
        SuperviseSseBroker broker = new SuperviseSseBroker();
        try {
            for (int i = 0; i < SuperviseSseBroker.MAX_CONNECTIONS_PER_USER + 3; i++) {
                SseEmitter emitter = broker.subscribe("10001", "10001-c" + i);
                assertNotNull(emitter);
            }
            assertEquals(SuperviseSseBroker.MAX_CONNECTIONS_PER_USER, broker.activeSubscribers());

            // 不同用户不受单用户上限互相挤出
            broker.subscribe("10002", "10002-c1");
            assertEquals(SuperviseSseBroker.MAX_CONNECTIONS_PER_USER + 1, broker.activeSubscribers());
        } finally {
            broker.shutdown();
        }
        assertEquals(0, broker.activeSubscribers());

        // 关闭后再订阅应立即结束且不计入活跃连接
        broker.subscribe("10001", "10001-after");
        assertEquals(0, broker.activeSubscribers());
    }
}
