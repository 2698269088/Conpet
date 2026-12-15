package com.conpet.qqbot.search;

import com.fasterxml.jackson.databind.ObjectMapper;
import okhttp3.OkHttpClient;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertThrows;

class WebSearchClientValidationTest {
    private final List<WebSearchClient> clients = List.of(
            new BochaSearchClient(new OkHttpClient(), new ObjectMapper(), "key", "http://localhost"),
            new DeepSeekSearchClient(new OkHttpClient(), new ObjectMapper(), "key", "http://localhost")
    );

    @Test
    void bothProvidersRejectInvalidQueriesBeforeNetworkCalls() {
        for (WebSearchClient client : clients) {
            assertThrows(IllegalArgumentException.class, () -> client.search(" "));
            assertThrows(IllegalArgumentException.class, () -> client.search("测试", 0));
            assertThrows(IllegalArgumentException.class, () -> client.search("测试", 51));
            assertThrows(IllegalArgumentException.class, () -> client.search("测".repeat(129)));
        }
    }
}
