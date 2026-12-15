package com.conpet.qqbot.qq;

import com.conpet.qqbot.config.BotConfig;
import com.conpet.qqbot.model.GroupMessageEvent;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import okhttp3.OkHttpClient;
import okhttp3.Response;
import okhttp3.WebSocket;
import okhttp3.WebSocketListener;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class QqGatewayClientTest {
    private MockWebServer server;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final AtomicReference<WebSocket> serverWebSocket = new AtomicReference<>();
    private QqGatewayClient gatewayClient;

    @BeforeEach
    void setUp() throws Exception {
        server = new MockWebServer();
        server.start();
    }

    @AfterEach
    void tearDown() throws Exception {
        if (gatewayClient != null) {
            gatewayClient.close();
        }
        WebSocket webSocket = serverWebSocket.getAndSet(null);
        if (webSocket != null) {
            webSocket.close(1000, "测试结束");
        }
        server.shutdown();
    }

    @Test
    void identifiesWithGroupIntentAndDispatchesGroupAtMessage() throws Exception {
        CountDownLatch messageReceived = new CountDownLatch(1);
        AtomicReference<GroupMessageEvent> receivedEvent = new AtomicReference<>();
        AtomicReference<JsonNode> identify = new AtomicReference<>();
        String webSocketUrl = server.url("/websocket").toString().replaceFirst("^http", "ws");

        server.enqueue(json("{\"url\":\"" + webSocketUrl + "\"}"));
        server.enqueue(new MockResponse().withWebSocketUpgrade(new WebSocketListener() {
            @Override
            public void onOpen(WebSocket webSocket, Response response) {
                serverWebSocket.set(webSocket);
                webSocket.send("{\"op\":10,\"d\":{\"heartbeat_interval\":60000}}");
            }

            @Override
            public void onMessage(WebSocket webSocket, String text) {
                try {
                    JsonNode payload = objectMapper.readTree(text);
                    if (payload.path("op").asInt() == 2) {
                        identify.set(payload);
                        webSocket.send("{\"op\":0,\"s\":1,\"t\":\"READY\",\"d\":{\"session_id\":\"session-1\",\"user\":{\"username\":\"测试机器人\"}}}");
                        webSocket.send("{\"op\":0,\"s\":2,\"t\":\"GROUP_AT_MESSAGE_CREATE\",\"d\":{\"id\":\"message-1\",\"group_openid\":\"group-1\",\"content\":\" 你好 \",\"author\":{\"member_openid\":\"member-1\",\"member_nickname\":\"成员一\"}}}");
                        webSocket.close(1000, "测试消息发送完成");
                    }
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            }
        }));

        BotConfig config = new BotConfig("app-id", "app-secret", Path.of("unused.db"), server.url("/").toString());
        AccessTokenSupplier tokens = () -> "QQBot test-token";
        QqApiClient apiClient = new QqApiClient(new OkHttpClient(), objectMapper, config, tokens);
        gatewayClient = new QqGatewayClient(
                new OkHttpClient(),
                objectMapper,
                apiClient,
                tokens,
                event -> {
                    receivedEvent.set(event);
                    messageReceived.countDown();
                }
        );

        gatewayClient.start();

        assertTrue(messageReceived.await(5, TimeUnit.SECONDS), "应及时收到模拟群消息");
        assertNotNull(identify.get());
        assertEquals(QqGatewayClient.GROUP_AND_C2C_INTENT, identify.get().path("d").path("intents").asLong());
        assertEquals("QQBot test-token", identify.get().path("d").path("token").asText());
        assertEquals(0, identify.get().path("d").path("shard").get(0).asInt());
        assertEquals(1, identify.get().path("d").path("shard").get(1).asInt());
        assertEquals("message-1", receivedEvent.get().id());
        assertEquals("group-1", receivedEvent.get().groupOpenid());
        assertEquals("member-1", receivedEvent.get().memberOpenid());
        assertEquals("成员一", receivedEvent.get().nickname());
        assertTrue(receivedEvent.get().atMessage());
    }

    private static MockResponse json(String body) {
        return new MockResponse().setHeader("Content-Type", "application/json").setBody(body);
    }
}
