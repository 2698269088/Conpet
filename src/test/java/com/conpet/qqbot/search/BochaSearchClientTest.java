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

class BochaSearchClientTest {
    private MockWebServer server;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private BochaSearchClient client;

    @BeforeEach
    void setUp() throws Exception {
        server = new MockWebServer();
        server.start();
        client = new BochaSearchClient(new OkHttpClient(), objectMapper, "bocha-key", server.url("/").toString());
    }

    @AfterEach
    void tearDown() throws Exception {
        server.shutdown();
    }

    @Test
    void searchUsesOfficialRequestAndMapsWebPages() throws Exception {
        server.enqueue(json("""
                {
                  "code": 200,
                  "log_id": "log-1",
                  "data": {
                    "webPages": {
                      "totalEstimatedMatches": 123,
                      "value": [{
                        "name": "搜索结果标题",
                        "url": "https://example.com/article",
                        "snippet": "短摘要",
                        "summary": "详细摘要",
                        "siteName": "Example",
                        "siteIcon": "https://example.com/icon.png",
                        "dateLastCrawled": "2026-12-15T00:00:00Z"
                      }]
                    }
                  }
                }
                """));

        WebSearchResult result = client.search("  测试搜索  ", 5, true, BochaFreshness.ONE_DAY);

        assertEquals(SearchProvider.BOCHA, result.provider());
        assertEquals("测试搜索", result.query());
        assertEquals(123, result.totalEstimatedMatches());
        assertEquals(1, result.results().size());
        WebSearchItem item = result.results().get(0);
        assertEquals("搜索结果标题", item.title());
        assertEquals("https://example.com/article", item.url());
        assertEquals("详细摘要", item.summary());
        assertEquals("Example", item.siteName());
        assertEquals("2026-12-15T00:00:00Z", item.sourceDate());
        assertNull(item.relevanceScore());

        RecordedRequest request = server.takeRequest();
        assertEquals("POST", request.getMethod());
        assertEquals("/v1/web-search", request.getPath());
        assertEquals("Bearer bocha-key", request.getHeader("Authorization"));
        JsonNode body = objectMapper.readTree(request.getBody().readUtf8());
        assertEquals("测试搜索", body.path("query").asText());
        assertEquals(5, body.path("count").asInt());
        assertEquals("oneDay", body.path("freshness").asText());
        assertEquals(true, body.path("summary").asBoolean());
    }

    @Test
    void businessErrorIsReportedEvenWithHttp200() {
        server.enqueue(json("{\"code\":403,\"msg\":\"API Key 无效\"}"));

        SearchApiException error = assertThrows(SearchApiException.class, () -> client.search("测试"));
        assertEquals("403", error.errorCode());
        assertEquals("博查", error.provider());
    }

    private static MockResponse json(String body) {
        return new MockResponse().setHeader("Content-Type", "application/json").setBody(body);
    }
}
