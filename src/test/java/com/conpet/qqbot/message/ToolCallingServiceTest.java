package com.conpet.qqbot.message;

import com.conpet.qqbot.config.BotConfig;
import com.conpet.qqbot.config.ImageRecognitionConfig;
import com.conpet.qqbot.config.RuntimeConfig;
import com.conpet.qqbot.config.SearchSettings;
import com.conpet.qqbot.config.SecurityConfig;
import com.conpet.qqbot.image.ChatModelClient;
import com.conpet.qqbot.image.DownloadedImage;
import com.conpet.qqbot.image.ToolCall;
import com.conpet.qqbot.image.ToolCallingClient;
import com.conpet.qqbot.image.ToolModelResponse;
import com.conpet.qqbot.image.ToolNotSupportedException;
import com.conpet.qqbot.resilience.CircuitBreaker;
import com.conpet.qqbot.resilience.ResilientExecutor;
import com.conpet.qqbot.resilience.TokenBucketRateLimiter;
import com.conpet.qqbot.search.SearchToolService;
import com.conpet.qqbot.web.WebPageContent;
import com.conpet.qqbot.web.WebPageImage;
import com.conpet.qqbot.web.WebPageParser;
import com.conpet.qqbot.web.WebPageToolService;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import okhttp3.OkHttpClient;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.time.Clock;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ToolCallingServiceTest {
    private MockWebServer server;
    private final ObjectMapper mapper = new ObjectMapper();

    @BeforeEach
    void setUp() throws Exception {
        server = new MockWebServer();
        server.start();
    }

    @AfterEach
    void tearDown() throws Exception {
        server.shutdown();
    }

    @Test
    void executesSearchToolAndReturnsAnswerWithSources() {
        server.enqueue(new MockResponse().setBody("""
                {"code":200,"data":{"webPages":{"value":[{"name":"标题","url":"https://example.com","snippet":"摘要"}]}}}
                """));
        SearchToolService search = searchService();
        SequenceToolClient client = new SequenceToolClient();
        ToolCallingService service = new ToolCallingService(client, search, new FallbackModel(), mapper);

        String answer = service.answer("group", "系统", "最新动态是什么");

        assertTrue(answer.contains("搜索答案"));
        assertTrue(answer.contains("https://example.com"));
        assertEquals(2, client.calls);
        assertEquals(4, client.lastMessages.size());
        assertEquals(1, server.getRequestCount());
    }

    @Test
    void unsupportedToolsFallsBackToPlainConversation() {
        ToolCallingClient unsupported = (messages, tools) -> {
            throw new ToolNotSupportedException("unsupported");
        };
        ToolCallingService service = new ToolCallingService(
                unsupported, searchService(), new FallbackModel(), mapper
        );

        assertEquals("普通回答", service.answer("group", "系统", "问题"));
    }

    @Test
    void executesWebFetchToolAndPassesThinkingFlag() {
        SequenceToolClient client = new SequenceToolClient();
        ToolCallingService service = new ToolCallingService(
                client, searchService(), new FallbackModel(), mapper, pageService()
        );

        String answer = service.answer("group-fetch", "系统", "看看 https://example.com/post", true);

        assertEquals("搜索答案", answer);
        assertTrue(client.thinking);
        assertEquals(2, client.calls);
        assertEquals(4, client.lastMessages.size());
        assertEquals("web_fetch", client.lastMessages.get(3).path("name").asText());
        assertTrue(client.lastMessages.get(3).path("content").asText().contains("示例正文内容"));
        assertTrue(client.lastMessages.get(3).path("content").asText().contains("https://example.com/a.jpg"));
    }

    @Test
    void explicitParseUsesModelAndAppendsExtractedImages() {
        ToolCallingService service = new ToolCallingService(
                new SequenceToolClient(), searchService(), new FallbackModel(), mapper, pageService()
        );

        String answer = service.explicitParse(
                "group-parse", "https://example.com/post", "系统", "历史", false
        );

        assertEquals("普通回答\n\n**页面图片**\n1. [示意图](https://example.com/a.jpg)", answer);
    }

    @Test
    void unsupportedToolsStillAutoFetchUrlsForPlainModelFallback() {
        AtomicInteger fetches = new AtomicInteger();
        WebPageParser parser = url -> {
            fetches.incrementAndGet();
            return samplePage(url);
        };
        WebPageToolService pages = new WebPageToolService(
                parser, mapper, new TokenBucketRateLimiter(), RuntimeConfig.defaults()
        );
        ToolCallingClient unsupported = (messages, tools) -> {
            throw new ToolNotSupportedException("unsupported");
        };
        ToolCallingService service = new ToolCallingService(
                unsupported, searchService(), new FallbackModel(), mapper, pages
        );

        assertEquals("普通回答", service.answer("group-fallback", "系统", "请总结 https://example.com/post"));
        assertEquals(1, fetches.get());
    }

    private WebPageToolService pageService() {
        WebPageParser parser = url -> samplePage(url);
        return new WebPageToolService(
                parser, mapper, new TokenBucketRateLimiter(), RuntimeConfig.defaults()
        );
    }

    private static WebPageContent samplePage(String url) {
        return new WebPageContent(
                url, "示例标题", "示例描述", "示例正文内容",
                List.of(new WebPageImage("https://example.com/a.jpg", "示意图", "", 100, 80)),
                false
        );
    }

    private SearchToolService searchService() {
        BotConfig config = new BotConfig(
                "app", "secret", Path.of("unused.db"), "https://qq.example",
                "bocha-key", server.url("/").toString(), "", BotConfig.DEFAULT_DEEPSEEK_BASE_URL,
                ImageRecognitionConfig.disabled(), RuntimeConfig.defaults(), SearchSettings.defaults(),
                SecurityConfig.defaults()
        );
        return new SearchToolService(
                config, new OkHttpClient(), mapper,
                new ResilientExecutor(0, new CircuitBreaker(3, 60, Clock.systemUTC())),
                new TokenBucketRateLimiter()
        );
    }

    private static final class SequenceToolClient implements ToolCallingClient {
        private int calls;
        private ArrayNode lastMessages;
        private boolean thinking;

        @Override
        public ToolModelResponse complete(ArrayNode messages, boolean toolsEnabled) {
            return complete(messages, toolsEnabled, false);
        }

        @Override
        public ToolModelResponse complete(ArrayNode messages, boolean toolsEnabled, boolean thinkingEnabled) {
            calls++;
            lastMessages = messages;
            thinking = thinkingEnabled;
            if (calls == 1) {
                ObjectMapper mapper = new ObjectMapper();
                ObjectNode arguments = messages.get(1).path("content").asText().contains("example.com")
                        ? mapper.createObjectNode().put("url", "https://example.com/post")
                        : mapper.createObjectNode().put("query", "最新动态");
                String toolName = messages.get(1).path("content").asText().contains("example.com")
                        ? "web_fetch" : "web_search";
                return new ToolModelResponse("", List.of(new ToolCall(
                        "call-1", toolName, arguments
                )), mapper.createObjectNode().put("role", "assistant"));
            }
            return new ToolModelResponse("搜索答案", List.of(), messages.get(0));
        }
    }

    private static final class FallbackModel implements ChatModelClient {
        @Override
        public boolean supportsVision() {
            return false;
        }

        @Override
        public String chatWithImages(String prompt, List<DownloadedImage> images) {
            return "普通回答";
        }

        @Override
        public String chatWithText(String prompt) {
            return "普通回答";
        }

        @Override
        public String chatWithSystem(String systemPrompt, String userPrompt) {
            return "普通回答";
        }
    }
}
