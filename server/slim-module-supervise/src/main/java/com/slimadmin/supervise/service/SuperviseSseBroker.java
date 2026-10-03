package com.slimadmin.supervise.service;

import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 数据监督 SSE 实时推送中心（向浏览器实时推送最新 CDC 变更事件与命中预警）
 */
@Slf4j
@Component
public class SuperviseSseBroker {

    private final Map<String, SseEmitter> clients = new ConcurrentHashMap<>();
    private final AtomicBoolean shuttingDown = new AtomicBoolean(false);
    private final ScheduledExecutorService heartbeatExec = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "fa-sup-sse-heartbeat");
        t.setDaemon(true);
        return t;
    });

    public SuperviseSseBroker() {
        heartbeatExec.scheduleWithFixedDelay(this::sendHeartbeat, 25, 25, TimeUnit.SECONDS);
    }

    public SseEmitter subscribe(String clientId) {
        SseEmitter emitter = new SseEmitter(0L);
        if (shuttingDown.get()) {
            emitter.complete();
            return emitter;
        }
        clients.put(clientId, emitter);
        emitter.onCompletion(() -> clients.remove(clientId));
        emitter.onTimeout(() -> clients.remove(clientId));
        emitter.onError(ex -> clients.remove(clientId));
        try {
            emitter.send(SseEmitter.event().name("connected").data(Map.of("clientId", clientId, "ts", System.currentTimeMillis())));
        } catch (IOException e) {
            clients.remove(clientId);
        }
        return emitter;
    }

    public int activeSubscribers() {
        return clients.size();
    }

    public void broadcast(String eventName, Object payload) {
        if (clients.isEmpty()) return;
        for (Map.Entry<String, SseEmitter> entry : clients.entrySet()) {
            try {
                entry.getValue().send(SseEmitter.event().name(eventName).data(payload));
            } catch (Exception e) {
                clients.remove(entry.getKey());
            }
        }
    }

    private void sendHeartbeat() {
        if (clients.isEmpty()) return;
        for (Map.Entry<String, SseEmitter> entry : clients.entrySet()) {
            try {
                entry.getValue().send(SseEmitter.event().comment("ping"));
            } catch (Exception e) {
                clients.remove(entry.getKey());
            }
        }
    }

    /**
     * 在容器收到关闭信号后、Tomcat 优雅排空活跃请求前立即主动结束所有 SSE 长连接，
     * 避免永不超时的 SseEmitter 拖满整个优雅停机宽限期。
     */
    @EventListener(ContextClosedEvent.class)
    public void onContextClosed() {
        shutdown();
    }

    @PreDestroy
    public void shutdown() {
        if (!shuttingDown.compareAndSet(false, true)) {
            return;
        }
        int active = clients.size();
        for (SseEmitter emitter : clients.values()) {
            try {
                emitter.complete();
            } catch (Exception ignored) {
            }
        }
        clients.clear();
        heartbeatExec.shutdown();
        try {
            if (!heartbeatExec.awaitTermination(2, TimeUnit.SECONDS)) {
                heartbeatExec.shutdownNow();
            }
        } catch (InterruptedException e) {
            heartbeatExec.shutdownNow();
            Thread.currentThread().interrupt();
        }
        if (active > 0) {
            log.info("SSE 推送中心已优雅关闭，主动释放长连接 {} 个", active);
        }
    }
}
