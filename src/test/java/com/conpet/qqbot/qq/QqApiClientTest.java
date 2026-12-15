package com.conpet.qqbot.qq;

import com.conpet.qqbot.config.BotConfig;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import okhttp3.OkHttpClient;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class QqApiClientTest {
    private MockWebServer server;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private QqApiClient apiClient;

    @BeforeEach
    void setUp() throws Exception {
        server = new MockWebServer();
        server.start();
        BotConfig config = new BotConfig("app-id", "app-secret", Path.of("unused.db"), server.url("/").toString());
        apiClient = new QqApiClient(new OkHttpClient(), objectMapper, config, () -> "QQBot test-token");
    }

    @AfterEach
    void tearDown() throws Exception {
        server.shutdown();
    }

    @Test
    void passiveMarkdownReplyUsesOfficialFields() throws Exception {
        server.enqueue(new MockResponse().setBody("{\"id\":\"reply-id\"}"));

        apiClient.postGroupMarkdown("group id", "message-id", "<qqbot-at-user id=\"member\" /> 你好");

        RecordedRequest request = server.takeRequest();
        assertEquals("POST", request.getMethod());
        assertEquals("/v2/groups/group%20id/messages", request.getPath());
        assertEquals("QQBot test-token", request.getHeader("Authorization"));
        JsonNode body = objectMapper.readTree(request.getBody().readUtf8());
        assertEquals(2, body.path("msg_type").asInt());
        assertEquals("message-id", body.path("msg_id").asText());
        assertEquals(1, body.path("msg_seq").asInt());
        assertEquals("<qqbot-at-user id=\"member\" /> 你好", body.path("markdown").path("content").asText());
    }

    @Test
    void openApiErrorContainsOfficialErrorCode() {
        server.enqueue(new MockResponse().setResponseCode(400).setBody("{\"err_code\":40034005,\"message\":\"expired\"}"));

        QqApiException error = assertThrows(
                QqApiException.class,
                () -> apiClient.postGroupMarkdown("group", "message", "你好")
        );
        assertEquals(40034005, error.errorCode());
        assertEquals(400, error.httpStatus());
    }
}
