package com.conpet.qqbot.image;

import com.conpet.qqbot.resilience.CircuitBreaker;
import com.conpet.qqbot.resilience.ResilientExecutor;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import okhttp3.OkHttpClient;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import org.junit.jupiter.api.Test;

import java.time.Clock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OpenAiToolCallingClientTest {
    @Test
    void sendsSearchAndWebFetchToolsWithDeepSeekThinkingSwitch() throws Exception {
        MockWebServer server = new MockWebServer();
        server.start();
        try {
            server.enqueue(new MockResponse().setBody("""
                    {"choices":[{"message":{"role":"assistant","content":"完成"}}]}
                    """));
            ObjectMapper mapper = new ObjectMapper();
            OpenAiToolCallingClient client = new OpenAiToolCallingClient(
                    new OkHttpClient(), mapper, "key", server.url("/").toString(), "deepseek-flash",
                    new ResilientExecutor(0, new CircuitBreaker(3, 60, Clock.systemUTC())),
                    false, "auto"
            );
            ArrayNode messages = mapper.createArrayNode();
            messages.addObject().put("role", "user").put("content", "解析网页");

            ToolModelResponse response = client.complete(messages, true, false);

            assertEquals("完成", response.content());
            JsonNode body = mapper.readTree(server.takeRequest().getBody().readUtf8());
            assertEquals("disabled", body.path("thinking").path("type").asText());
            assertEquals("none", body.path("reasoning_effort").asText());
            assertEquals(2, body.path("tools").size());
            assertEquals("web_search", body.path("tools").get(0).path("function").path("name").asText());
            assertEquals("web_fetch", body.path("tools").get(1).path("function").path("name").asText());
            assertTrue(body.path("tools").get(1).path("function").path("parameters")
                    .path("properties").has("url"));
        } finally {
            server.shutdown();
        }
    }
}
