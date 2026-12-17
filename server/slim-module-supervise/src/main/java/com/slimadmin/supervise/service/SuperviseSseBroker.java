package com.slimadmin.supervise.service;

import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 数据监督 SSE 实时推送中心（向浏览器实时推送最新 CDC 变更事件与命中预警）
 */
@Slf4j
@Component
public class SuperviseSseBroker {

    static final int MAX_CONNECTIONS_PER_USER = 5;

    private static final class SseClient {
        final String clientId;
        final String userId;
        final SseEmitter emitter;
        final long createdAtNanos;
        final Object sendLock = new Object();
        final AtomicBoolean closed = new AtomicBoolean(false);

        SseClient(String clientId, String userId, SseEmitter emitter) {
            this.clientId = clientId;
            this.userId = userId;
            this.emitter = emitter;
            this.createdAtNanos = System.nanoTime();
        }
    }

    private final Map<String, SseClient> clients = new ConcurrentHashMap<>();
    private final AtomicBoolean shuttingDown = new AtomicBoolean(false);
    private final ScheduledExecutorService heartbeatExec = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "slim-sup-sse-heartbeat");
        t.setDaemon(true);
        return t;
    });

    public SuperviseSseBroker() {
        heartbeatExec.scheduleWithFixedDelay(this::sendHeartbeat, 25, 25, TimeUnit.SECONDS);
    }

    public SseEmitter subscribe(String userId, String clientId) {
        SseEmitter emitter = new SseEmitter(0L);
        if (shuttingDown.get()) {
            emitter.complete();
            return emitter;
        }
        String normalizedUserId = (userId == null || userId.isBlank()) ? clientId : userId;
        evictOverflowConnections(normalizedUserId);

        SseClient client = new SseClient(clientId, normalizedUserId, emitter);
        clients.put(clientId, client);
        emitter.onCompletion(() -> detachClient(client));
        emitter.onTimeout(() -> closeAndDetach(client));
        emitter.onError(ex -> detachClient(client));

        if (!sendSafely(client, SseEmitter.event()
                .name("connected")
                .data(Map.of("clientId", clientId, "ts", System.currentTimeMillis())))) {
            completeQuietly(client);
        }
        return emitter;
    }

    public int activeSubscribers() {
        return clients.size();
    }

    public void broadcast(String eventName, Object payload) {
        if (clients.isEmpty() || shuttingDown.get()) return;
        for (SseClient client : List.copyOf(clients.values())) {
            sendSafely(client, SseEmitter.event().name(eventName).data(payload));
        }
    }

    private void sendHeartbeat() {
        if (clients.isEmpty() || shuttingDown.get()) return;
        for (SseClient client : List.copyOf(clients.values())) {
            sendSafely(client, SseEmitter.event().comment("ping"));
        }
    }

    private boolean sendSafely(SseClient client, SseEmitter.SseEventBuilder event) {
        if (client.closed.get()) {
            return false;
        }
        synchronized (client.sendLock) {
            if (client.closed.get()) {
                return false;
            }
            try {
                client.emitter.send(event);
                return true;
            } catch (Exception e) {
                log.debug("SSE push failed for client {}: {}", client.clientId, e.getMessage());
                detachClient(client);
                return false;
            }
        }
    }

    private void evictOverflowConnections(String userId) {
        List<SseClient> userClients = clients.values().stream()
                .filter(c -> userId.equals(c.userId) && !c.closed.get())
                .sorted(Comparator.comparingLong(c -> c.createdAtNanos))
                .toList();
        int overflow = userClients.size() - MAX_CONNECTIONS_PER_USER + 1;
        for (int i = 0; i < overflow; i++) {
            closeAndDetach(userClients.get(i));
        }
    }

    private void detachClient(SseClient client) {
        client.closed.set(true);
        clients.remove(client.clientId, client);
    }

    private void closeAndDetach(SseClient client) {
        boolean firstClose = client.closed.compareAndSet(false, true);
        clients.remove(client.clientId, client);
        if (firstClose) {
            completeQuietly(client);
        }
    }

    private void completeQuietly(SseClient client) {
        synchronized (client.sendLock) {
            try {
                client.emitter.complete();
            } catch (Exception ignored) {
                // ignore already-completed emitter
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
        List<SseClient> activeClients = List.copyOf(clients.values());
        for (SseClient client : activeClients) {
            closeAndDetach(client);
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
        if (!activeClients.isEmpty()) {
            log.info("SSE 推送中心已优雅关闭，主动释放长连接 {} 个", activeClients.size());
        }
    }
}
