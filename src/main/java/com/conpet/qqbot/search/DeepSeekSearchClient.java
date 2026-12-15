package com.conpet.qqbot.search;

import com.conpet.qqbot.config.BotConfig;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import okhttp3.OkHttpClient;

import java.util.ArrayList;
import java.util.List;

public final class DeepSeekSearchClient implements WebSearchClient {
    private final JsonHttpClient httpClient;
    private final ObjectMapper objectMapper;
    private final String apiKey;
    private final String baseUrl;

    public DeepSeekSearchClient(
            OkHttpClient httpClient,
            ObjectMapper objectMapper,
            String apiKey,
            String baseUrl
    ) {
        this.httpClient = new JsonHttpClient(httpClient, objectMapper);
        this.objectMapper = objectMapper;
        this.apiKey = SearchSupport.requireApiKey(apiKey, "DeepSeek");
        this.baseUrl = SearchSupport.normalizeBaseUrl(baseUrl);
    }

    public static DeepSeekSearchClient fromConfig(
            OkHttpClient httpClient,
            ObjectMapper objectMapper,
            BotConfig config
    ) {
        String apiKey = config.deepSeekApiKey()
                .orElseThrow(() -> new IllegalStateException("未配置 DEEPSEEK_API_KEY"));
        return new DeepSeekSearchClient(httpClient, objectMapper, apiKey, config.deepSeekBaseUrl());
    }

    @Override
    public SearchProvider provider() {
        return SearchProvider.DEEPSEEK;
    }

    @Override
    public WebSearchResult search(String query, int count, boolean includeDetails) {
        String normalizedQuery = SearchSupport.validate(query, count);
        ObjectNode payload = objectMapper.createObjectNode();
        payload.put("query", normalizedQuery);
        payload.put("count", count);
        payload.put("need_content", includeDetails);

        JsonNode response = httpClient.post(
                "DeepSeek",
                baseUrl + "/v1/tools/search",
                apiKey,
                payload
        );
        List<WebSearchItem> items = new ArrayList<>();
        for (JsonNode result : response.path("results")) {
            items.add(new WebSearchItem(
                    SearchSupport.text(result, "title"),
                    SearchSupport.text(result, "url"),
                    SearchSupport.text(result, "snippet"),
                    SearchSupport.text(result, "summary"),
                    SearchSupport.text(result, "content"),
                    SearchSupport.text(result, "site_name"),
                    SearchSupport.text(result, "site_icon"),
                    SearchSupport.text(result, "date"),
                    SearchSupport.decimal(result, "rerank_score"),
                    SearchSupport.integer(result, "authority")
            ));
        }
        return new WebSearchResult(SearchProvider.DEEPSEEK, normalizedQuery, null, items);
    }
}
