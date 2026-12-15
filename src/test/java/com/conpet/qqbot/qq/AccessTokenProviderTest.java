package com.conpet.qqbot.qq;

import com.conpet.qqbot.config.BotConfig;
import com.conpet.qqbot.support.MutableClock;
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
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AccessTokenProviderTest {
    private MockWebServer server;
    private final ObjectMapper objectMapper = new ObjectMapper();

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
    void tokenIsCachedAndRefreshedBeforeExpiry() throws Exception {
        server.enqueue(json("{\"access_token\":\"token-a\",\"expires_in\":\"7200\"}"));
        server.enqueue(json("{\"access_token\":\"token-b\",\"expires_in\":\"7200\"}"));
        MutableClock clock = new MutableClock(Instant.parse("2026-12-15T00:00:00Z"), ZoneOffset.UTC);
        AccessTokenProvider provider = new AccessTokenProvider(new OkHttpClient(), objectMapper, config(), clock);

        assertEquals("QQBot token-a", provider.authorization());
        assertEquals("QQBot token-a", provider.authorization());
        assertEquals(1, server.getRequestCount());

        clock.advance(Duration.ofSeconds(7_141));
        assertEquals("QQBot token-b", provider.authorization());
        assertEquals(2, server.getRequestCount());

        RecordedRequest request = server.takeRequest();
        JsonNode body = objectMapper.readTree(request.getBody().readUtf8());
        assertEquals("app-id", body.path("appId").asText());
        assertEquals("app-secret", body.path("clientSecret").asText());
    }

    @Test
    void businessErrorIsReportedEvenWithHttp200() {
        server.enqueue(json("{\"code\":100016,\"message\":\"invalid appid or secret\"}"));
        AccessTokenProvider provider = new AccessTokenProvider(
                new OkHttpClient(), objectMapper, config(), mutableClockAtStart()
        );

        QqApiException error = assertThrows(QqApiException.class, provider::authorization);
        assertEquals(100016, error.errorCode());
    }

    private MutableClock mutableClockAtStart() {
        return new MutableClock(Instant.parse("2026-12-15T00:00:00Z"), ZoneOffset.UTC);
    }

    private BotConfig config() {
        return new BotConfig("app-id", "app-secret", Path.of("unused.db"), server.url("/").toString());
    }

    private static MockResponse json(String body) {
        return new MockResponse().setHeader("Content-Type", "application/json").setBody(body);
    }
}
