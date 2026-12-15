package com.conpet.qqbot.search;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import okhttp3.OkHttpClient;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DeepSeekSearchClientTest {
    private MockWebServer server;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private DeepSeekSearchClient client;

    @BeforeEach
    void setUp() throws Exception {
        server = new MockWebServer();
        server.start();
        client = new DeepSeekSearchClient(new OkHttpClient(), objectMapper, "deepseek-key", server.url("/").toString());
    }

    @AfterEach
    void tearDown() throws Exception {
        server.shutdown();
    }

    @Test
    void searchUsesOfficialRequestAndMapsStructuredResults() throws Exception {
        server.enqueue(json("""
                {
                  "results": [{
                    "rerank_score": 2.4,
                    "title": "DeepSeek 搜索结果",
                    "url": "https://example.com/deepseek",
                    "snippet": "短摘要",
                    "summary": "长摘要",
                    "content": "网页正文",
                    "site_name": "Example News",
                    "site_icon": "https://example.com/favicon.ico",
                    "date": "2026-12-01T00:00:00+00:00",
                    "authority": 3
                  }]
                }
                """));

        WebSearchResult result = client.search("  DeepSeek 搜索  ", 5, true);

        assertEquals(SearchProvider.DEEPSEEK, result.provider());
        assertEquals("DeepSeek 搜索", result.query());
        assertNull(result.totalEstimatedMatches());
        assertEquals(1, result.results().size());
        WebSearchItem item = result.results().get(0);
        assertEquals("DeepSeek 搜索结果", item.title());
        assertEquals("网页正文", item.content());
        assertEquals("Example News", item.siteName());
        assertEquals(2.4, item.relevanceScore());
        assertEquals(3, item.authority());

        RecordedRequest request = server.takeRequest();
        assertEquals("POST", request.getMethod());
        assertEquals("/v1/tools/search", request.getPath());
        assertEquals("Bearer deepseek-key", request.getHeader("Authorization"));
        JsonNode body = objectMapper.readTree(request.getBody().readUtf8());
        assertEquals("DeepSeek 搜索", body.path("query").asText());
        assertEquals(5, body.path("count").asInt());
        assertTrue(body.path("need_content").asBoolean());
    }

    @Test
    void emptyResultSetIsValid() {
        server.enqueue(json("{\"results\":[]}"));

        WebSearchResult result = client.search("没有结果");

        assertTrue(result.results().isEmpty());
    }

    @Test
    void openAiCompatibleErrorIsPreserved() {
        server.enqueue(json("{\"error\":{\"message\":\"请求过多\",\"type\":\"rate_limit_error\",\"code\":\"rate_limit\"}}")
                .setResponseCode(429));

        SearchApiException error = assertThrows(SearchApiException.class, () -> client.search("测试"));
        assertEquals(429, error.httpStatus());
        assertEquals("rate_limit", error.errorCode());
        assertEquals("DeepSeek", error.provider());
    }

    private static MockResponse json(String body) {
        return new MockResponse().setHeader("Content-Type", "application/json").setBody(body);
    }
}
