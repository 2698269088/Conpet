package com.conpet.qqbot.qq;

import com.conpet.qqbot.model.GroupMessageEvent;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.WebSocket;
import okhttp3.WebSocketListener;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

public final class QqGatewayClient implements AutoCloseable {
    public static final long GROUP_AND_C2C_INTENT = 1L << 25;
    private static final Logger log = LoggerFactory.getLogger(QqGatewayClient.class);

    private final OkHttpClient httpClient;
    private final ObjectMapper objectMapper;
    private final QqApiClient apiClient;
    private final AccessTokenSupplier tokenSupplier;
    private final Consumer<GroupMessageEvent> messageConsumer;
    private final ScheduledExecutorService scheduler;
    private final AtomicBoolean running = new AtomicBoolean();
    private final AtomicBoolean reconnectScheduled = new AtomicBoolean();
    private final AtomicBoolean heartbeatAcknowledged = new AtomicBoolean(true);
    private final AtomicBoolean hasSequence = new AtomicBoolean();
    private final AtomicLong lastSequence = new AtomicLong();
    private final AtomicReference<WebSocket> webSocket = new AtomicReference<>();
    private final ReconnectBackoff reconnectBackoff = new ReconnectBackoff(1_000, 60_000);

    private volatile String sessionId;
    private volatile ScheduledFuture<?> heartbeatTask;
    private volatile ScheduledFuture<?> reconnectTask;

    public QqGatewayClient(
            OkHttpClient httpClient,
            ObjectMapper objectMapper,
            QqApiClient apiClient,
            AccessTokenSupplier tokenSupplier,
            Consumer<GroupMessageEvent> messageConsumer
    ) {
        this.httpClient = httpClient;
        this.objectMapper = objectMapper;
        this.apiClient = apiClient;
        this.tokenSupplier = tokenSupplier;
        this.messageConsumer = messageConsumer;
        this.scheduler = Executors.newSingleThreadScheduledExecutor(new DaemonThreadFactory());
    }

    public boolean isConnected() {
        return running.get() && webSocket.get() != null;
    }

    public void start() {
        if (running.compareAndSet(false, true)) {
            connect();
        }
    }

    private void connect() {
        if (!running.get() || webSocket.get() != null) {
            return;
        }
        try {
            String gatewayUrl = apiClient.gatewayUrl();
            Request request = new Request.Builder().url(gatewayUrl).build();
            httpClient.newWebSocket(request, new GatewayListener());
        } catch (RuntimeException e) {
            log.error("连接 QQ WebSocket Gateway 失败：{}", e.getMessage());
            scheduleReconnect();
        }
    }

    private void handlePayload(String text, WebSocket socket) {
        try {
            JsonNode payload = objectMapper.readTree(text);
            if (payload.has("s") && !payload.path("s").isNull()) {
                lastSequence.set(payload.path("s").asLong());
                hasSequence.set(true);
            }
            int opcode = payload.path("op").asInt(-1);
            switch (opcode) {
                case 0 -> dispatch(payload);
                case 1 -> sendHeartbeat(socket);
                case 7 -> requestReconnect(socket, "服务器要求重新连接");
                case 9 -> {
                    invalidateSession();
                    requestReconnect(socket, "WebSocket 会话已失效");
                }
                case 10 -> handleHello(payload, socket);
                case 11 -> heartbeatAcknowledged.set(true);
                default -> log.debug("忽略未知 WebSocket opcode：{}", opcode);
            }
        } catch (Exception e) {
            log.error("处理 QQ WebSocket 消息失败：{}", e.getMessage());
        }
    }

    private void dispatch(JsonNode payload) {
        String type = payload.path("t").asText("");
        JsonNode data = payload.path("d");
        if ("READY".equals(type)) {
            sessionId = data.path("session_id").asText("");
            reconnectBackoff.reset();
            heartbeatAcknowledged.set(true);
            log.info("QQ 机器人已连接：{}", data.path("user").path("username").asText("未知机器人"));
            return;
        }
        if ("RESUMED".equals(type)) {
            reconnectBackoff.reset();
            heartbeatAcknowledged.set(true);
            log.info("QQ WebSocket 会话已恢复");
            return;
        }
        if ("GROUP_AT_MESSAGE_CREATE".equals(type) || "GROUP_MESSAGE_CREATE".equals(type)) {
            GroupMessageEvent event = GroupMessageEvent.fromJson(data, "GROUP_AT_MESSAGE_CREATE".equals(type));
            messageConsumer.accept(event);
        }
    }

    private void handleHello(JsonNode payload, WebSocket socket) {
        long interval = payload.path("d").path("heartbeat_interval").asLong(45_000);
        if (interval <= 0) {
            interval = 45_000;
        }
        heartbeatAcknowledged.set(true);
        sendIdentifyOrResume(socket);
        startHeartbeat(interval);
    }

    private void sendIdentifyOrResume(WebSocket socket) {
        ObjectNode payload = objectMapper.createObjectNode();
        ObjectNode data;
        String currentSession = sessionId;
        if (currentSession == null || currentSession.isBlank()) {
            payload.put("op", 2);
            data = payload.putObject("d");
            data.put("token", tokenSupplier.authorization());
            data.put("intents", GROUP_AND_C2C_INTENT);
            data.putArray("shard").add(0).add(1);
            ObjectNode properties = data.putObject("properties");
            properties.put("$os", System.getProperty("os.name", "unknown"));
            properties.put("$browser", "conpet-qq-bot");
            properties.put("$device", "conpet-qq-bot");
        } else {
            payload.put("op", 6);
            data = payload.putObject("d");
            data.put("token", tokenSupplier.authorization());
            data.put("session_id", currentSession);
            data.put("seq", lastSequence.get());
        }
        send(socket, payload);
    }

    private synchronized void startHeartbeat(long intervalMillis) {
        cancelHeartbeat();
        heartbeatTask = scheduler.scheduleWithFixedDelay(() -> {
            WebSocket socket = webSocket.get();
            if (!running.get() || socket == null) {
                return;
            }
            if (!heartbeatAcknowledged.get()) {
                log.warn("QQ WebSocket 心跳超时，准备重连");
                requestReconnect(socket, "心跳超时");
                return;
            }
            heartbeatAcknowledged.set(false);
            sendHeartbeat(socket);
        }, intervalMillis, intervalMillis, TimeUnit.MILLISECONDS);
    }

    private void sendHeartbeat(WebSocket socket) {
        ObjectNode payload = objectMapper.createObjectNode();
        payload.put("op", 1);
        if (hasSequence.get()) {
            payload.put("d", lastSequence.get());
        } else {
            payload.putNull("d");
        }
        send(socket, payload);
    }

    private void send(WebSocket socket, JsonNode payload) {
        if (!socket.send(payload.toString())) {
            log.warn("QQ WebSocket 数据发送失败，准备重连");
            requestReconnect(socket, "发送失败");
        }
    }

    private void requestReconnect(WebSocket socket, String reason) {
        if (!running.get()) {
            return;
        }
        log.info("QQ WebSocket 即将重连：{}", reason);
        webSocket.compareAndSet(socket, null);
        cancelHeartbeat();
        socket.close(1000, reason);
        scheduleReconnect();
    }

    private void scheduleReconnect() {
        if (!running.get() || !reconnectScheduled.compareAndSet(false, true)) {
            return;
        }
        long delay = reconnectBackoff.nextDelayMillis();
        reconnectTask = scheduler.schedule(() -> {
            reconnectScheduled.set(false);
            connect();
        }, delay, TimeUnit.MILLISECONDS);
    }

    private void invalidateSession() {
        sessionId = null;
        hasSequence.set(false);
        lastSequence.set(0);
    }

    private synchronized void cancelHeartbeat() {
        if (heartbeatTask != null) {
            heartbeatTask.cancel(false);
            heartbeatTask = null;
        }
    }

    static boolean shouldResumeAfterClose(int closeCode) {
        return closeCode == 4008 || closeCode == 4009;
    }

    static boolean isFatalCloseCode(int closeCode) {
        return closeCode == 4914 || closeCode == 4915;
    }

    @Override
    public void close() {
        if (!running.getAndSet(false)) {
            scheduler.shutdownNow();
            return;
        }
        cancelHeartbeat();
        if (reconnectTask != null) {
            reconnectTask.cancel(false);
        }
        WebSocket socket = webSocket.getAndSet(null);
        if (socket != null) {
            socket.close(1000, "应用关闭");
        }
        scheduler.shutdownNow();
    }

    private final class GatewayListener extends WebSocketListener {
        @Override
        public void onOpen(WebSocket socket, Response response) {
            webSocket.set(socket);
            log.info("QQ WebSocket 连接已建立");
        }

        @Override
        public void onMessage(WebSocket socket, String text) {
            handlePayload(text, socket);
        }

        @Override
        public void onClosing(WebSocket socket, int code, String reason) {
            log.info("QQ WebSocket 正在关闭，代码 {}，原因 {}", code, reason);
        }

        @Override
        public void onClosed(WebSocket socket, int code, String reason) {
            webSocket.compareAndSet(socket, null);
            cancelHeartbeat();
            if (isFatalCloseCode(code)) {
                running.set(false);
                log.error("QQ WebSocket 已停止，代码 {}，请检查机器人状态或运行环境", code);
                return;
            }
            if (!shouldResumeAfterClose(code)) {
                invalidateSession();
            }
            scheduleReconnect();
        }

        @Override
        public void onFailure(WebSocket socket, Throwable error, Response response) {
            webSocket.compareAndSet(socket, null);
            cancelHeartbeat();
            if (running.get()) {
                log.warn("QQ WebSocket 连接异常：{}", error.getMessage());
                scheduleReconnect();
            }
        }
    }

    private static final class DaemonThreadFactory implements ThreadFactory {
        @Override
        public Thread newThread(Runnable runnable) {
            Thread thread = new Thread(runnable, "qq-gateway-scheduler");
            thread.setDaemon(true);
            return thread;
        }
    }
}
