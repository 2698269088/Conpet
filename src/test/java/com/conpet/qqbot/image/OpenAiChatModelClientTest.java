package com.conpet.qqbot.image;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import okhttp3.OkHttpClient;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OpenAiChatModelClientTest {
    private MockWebServer server;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private OpenAiChatModelClient client;

    @BeforeEach
    void setUp() throws Exception {
        server = new MockWebServer();
        server.start();
        client = new OpenAiChatModelClient(
                new OkHttpClient(), objectMapper, "model-key", server.url("/").toString(), "vision-model", true
        );
    }

    @AfterEach
    void tearDown() throws Exception {
        server.shutdown();
    }

    @Test
    void sendsImagesAsOpenAiCompatibleContentBlocks() throws Exception {
        server.enqueue(new MockResponse().setBody("{\"choices\":[{\"message\":{\"content\":\"图片答案\"}}]}"));
        DownloadedImage image = new DownloadedImage("a.jpg", "image/jpeg", new byte[]{1, 2, 3});

        String answer = client.chatWithImages("描述图片", List.of(image, image));

        assertEquals("图片答案", answer);
        RecordedRequest request = server.takeRequest();
        assertEquals("/chat/completions", request.getPath());
        assertEquals("Bearer model-key", request.getHeader("Authorization"));
        JsonNode body = objectMapper.readTree(request.getBody().readUtf8());
        assertEquals("vision-model", body.path("model").asText());
        JsonNode content = body.path("messages").get(1).path("content");
        assertEquals(3, content.size());
        assertEquals("text", content.get(0).path("type").asText());
        assertTrue(content.get(1).path("image_url").path("url").asText().startsWith("data:image/jpeg;base64,"));
    }

    @Test
    void disablesOpenAiCompatibleThinkingByDefaultAndAllowsPerRequestOverride() throws Exception {
        server.enqueue(new MockResponse().setBody("{\"choices\":[{\"message\":{\"content\":\"关闭思考回答\"}}]}"));
        server.enqueue(new MockResponse().setBody("{\"choices\":[{\"message\":{\"content\":\"开启思考回答\"}}]}"));

        assertEquals("关闭思考回答", client.chatWithSystem("系统", "问题"));
        JsonNode disabled = objectMapper.readTree(server.takeRequest().getBody().readUtf8());
        assertEquals("none", disabled.path("reasoning_effort").asText());
        assertTrue(disabled.path("thinking").isMissingNode());

        assertEquals("开启思考回答", client.chatWithSystem("系统", "问题", true));
        JsonNode enabled = objectMapper.readTree(server.takeRequest().getBody().readUtf8());
        assertTrue(enabled.path("reasoning_effort").isMissingNode());
        assertTrue(enabled.path("thinking").isMissingNode());
    }

    @Test
    void deepSeekModelSendsNativeThinkingObject() throws Exception {
        OpenAiChatModelClient deepSeek = new OpenAiChatModelClient(
                new OkHttpClient(), objectMapper, "model-key", server.url("/").toString(),
                "deepseek-flash", false, false, "auto"
        );
        server.enqueue(new MockResponse().setBody("{\"choices\":[{\"message\":{\"content\":\"回答\"}}]}"));

        deepSeek.chatWithSystem("系统", "问题");

        JsonNode body = objectMapper.readTree(server.takeRequest().getBody().readUtf8());
        assertEquals("disabled", body.path("thinking").path("type").asText());
        assertEquals("none", body.path("reasoning_effort").asText());
    }

    @Test
    void sendsOcrFallbackAsPlainTextMessage() throws Exception {
        server.enqueue(new MockResponse().setBody("{\"choices\":[{\"message\":{\"content\":\"文字答案\"}}]}"));

        String answer = client.chatWithText("OCR 文字");

        assertEquals("文字答案", answer);
        JsonNode body = objectMapper.readTree(server.takeRequest().getBody().readUtf8());
        assertEquals("OCR 文字", body.path("messages").get(1).path("content").asText());
    }
}
