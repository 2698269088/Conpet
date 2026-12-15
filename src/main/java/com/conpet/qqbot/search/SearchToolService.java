package com.conpet.qqbot.search;

import com.conpet.qqbot.config.BotConfig;
import com.conpet.qqbot.config.RuntimeConfig;
import com.conpet.qqbot.config.SearchSettings;
import com.conpet.qqbot.resilience.ResilientExecutor;
import com.conpet.qqbot.resilience.TokenBucketRateLimiter;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import okhttp3.OkHttpClient;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class SearchToolService {
    private final List<WebSearchClient> clients;
    private final SearchSettings settings;
    private final RuntimeConfig runtime;
    private final ResilientExecutor resilient;
    private final TokenBucketRateLimiter rateLimiter;
    private final ObjectMapper objectMapper;

    public SearchToolService(
            BotConfig config,
            OkHttpClient httpClient,
            ObjectMapper objectMapper,
            ResilientExecutor resilient,
            TokenBucketRateLimiter rateLimiter
    ) {
        this.objectMapper = objectMapper;
        this.settings = config.search();
        this.runtime = config.runtime();
        this.resilient = resilient;
        this.rateLimiter = rateLimiter;
        this.clients = new ArrayList<>();
        config.bochaApiKey().ifPresent(key -> clients.add(
                new BochaSearchClient(httpClient, objectMapper, key, config.bochaBaseUrl())
        ));
        config.deepSeekApiKey().ifPresent(key -> clients.add(
                new DeepSeekSearchClient(httpClient, objectMapper, key, config.deepSeekBaseUrl())
        ));
        clients.sort(Comparator.comparingInt(client -> client.provider().id().equals(settings.defaultProvider()) ? 0 : 1));
    }

    public WebSearchResult search(String groupOpenid, String query) {
        if (!rateLimiter.tryAcquire("search:" + groupOpenid, runtime.searchGroupPerMinute())) {
            throw new SearchApiException("search", "搜索请求过于频繁，请稍后再试");
        }
        if (clients.isEmpty()) {
            throw new SearchApiException("search", "未配置联网搜索 API Key");
        }
        RuntimeException last = null;
        int attempts = settings.fallbackEnabled() ? clients.size() : 1;
        for (int i = 0; i < attempts; i++) {
            WebSearchClient client = clients.get(i);
            try {
                return resilient.execute("search:" + client.provider().id(),
                        () -> client.search(query, settings.resultCount(), false));
            } catch (IllegalArgumentException e) {
                throw e;
            } catch (RuntimeException e) {
                last = e;
            }
        }
        throw last == null ? new SearchApiException("search", "搜索失败") : last;
    }

    public String asToolJson(WebSearchResult result) {
        ObjectNode root = objectMapper.createObjectNode();
        root.put("provider", result.provider().id());
        root.put("query", result.query());
        ArrayNode items = root.putArray("results");
        for (WebSearchItem item : result.results()) {
            ObjectNode node = items.addObject();
            node.put("title", item.title());
            node.put("url", item.url());
            node.put("snippet", limit(item.snippet(), 500));
            node.put("summary", limit(item.summary(), 1000));
        }
        return root.toString();
    }

    public String appendSources(String answer, List<WebSearchResult> searches) {
        if (searches.isEmpty()) {
            return answer == null ? "" : answer;
        }
        StringBuilder result = new StringBuilder(answer == null ? "" : answer);
        result.append("\n\n**来源**");
        int index = 1;
        for (WebSearchResult search : searches) {
            for (WebSearchItem item : search.results()) {
                if (item.url() == null || item.url().isBlank() || index > 5) {
                    continue;
                }
                result.append('\n').append(index++).append(". [")
                        .append(item.title().replace("[", "").replace("]", ""))
                        .append("](").append(item.url()).append(')');
            }
        }
        return result.toString();
    }

    public String raw(WebSearchResult result) {
        StringBuilder text = new StringBuilder("搜索结果：");
        int index = 1;
        for (WebSearchItem item : result.results()) {
            text.append('\n').append(index++).append(". ").append(item.title())
                    .append('\n').append(item.url()).append('\n').append(limit(item.snippet(), 300));
        }
        return text.toString();
    }

    private static String limit(String text, int maximum) {
        if (text == null) {
            return "";
        }
        return text.length() <= maximum ? text : text.substring(0, maximum);
    }
}
