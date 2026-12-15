package com.conpet.qqbot.search;

import com.conpet.qqbot.config.BotConfig;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import okhttp3.OkHttpClient;

import java.util.ArrayList;
import java.util.List;

public final class BochaSearchClient implements WebSearchClient {
    private final JsonHttpClient httpClient;
    private final ObjectMapper objectMapper;
    private final String apiKey;
    private final String baseUrl;

    public BochaSearchClient(
            OkHttpClient httpClient,
            ObjectMapper objectMapper,
            String apiKey,
            String baseUrl
    ) {
        this.httpClient = new JsonHttpClient(httpClient, objectMapper);
        this.objectMapper = objectMapper;
        this.apiKey = SearchSupport.requireApiKey(apiKey, "博查");
        this.baseUrl = SearchSupport.normalizeBaseUrl(baseUrl);
    }

    public static BochaSearchClient fromConfig(
            OkHttpClient httpClient,
            ObjectMapper objectMapper,
            BotConfig config
    ) {
        String apiKey = config.bochaApiKey()
                .orElseThrow(() -> new IllegalStateException("未配置 BOCHA_API_KEY"));
        return new BochaSearchClient(httpClient, objectMapper, apiKey, config.bochaBaseUrl());
    }

    @Override
    public SearchProvider provider() {
        return SearchProvider.BOCHA;
    }

    @Override
    public WebSearchResult search(String query, int count, boolean includeDetails) {
        return search(query, count, includeDetails, BochaFreshness.NO_LIMIT);
    }

    public WebSearchResult search(
            String query,
            int count,
            boolean includeDetails,
            BochaFreshness freshness
    ) {
        String normalizedQuery = SearchSupport.validate(query, count);
        if (freshness == null) {
            throw new IllegalArgumentException("博查搜索时间范围不能为空");
        }
        ObjectNode payload = objectMapper.createObjectNode();
        payload.put("query", normalizedQuery);
        payload.put("summary", includeDetails);
        payload.put("freshness", freshness.apiValue());
        payload.put("count", count);

        JsonNode response = httpClient.post(
                "博查",
                baseUrl + "/v1/web-search",
                apiKey,
                payload
        );
        if (response.has("code") && response.path("code").asInt() != 200) {
            String code = response.path("code").asText();
            String message = response.path("msg").asText(response.path("message").asText("未知错误"));
            throw new SearchApiException(
                    "博查",
                    "博查搜索接口调用失败，错误码 " + code + "：" + message,
                    200,
                    code
            );
        }

        JsonNode webPages = response.path("data").path("webPages");
        List<WebSearchItem> items = new ArrayList<>();
        for (JsonNode result : webPages.path("value")) {
            items.add(new WebSearchItem(
                    SearchSupport.text(result, "name"),
                    SearchSupport.text(result, "url"),
                    SearchSupport.text(result, "snippet"),
                    SearchSupport.text(result, "summary"),
                    "",
                    SearchSupport.text(result, "siteName"),
                    SearchSupport.text(result, "siteIcon"),
                    SearchSupport.text(result, "dateLastCrawled"),
                    null,
                    null
            ));
        }
        Long total = webPages.hasNonNull("totalEstimatedMatches")
                ? webPages.path("totalEstimatedMatches").asLong()
                : null;
        return new WebSearchResult(SearchProvider.BOCHA, normalizedQuery, total, items);
    }
}
