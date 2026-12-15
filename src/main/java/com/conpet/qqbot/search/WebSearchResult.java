package com.conpet.qqbot.search;

import java.util.List;

public record WebSearchResult(
        SearchProvider provider,
        String query,
        Long totalEstimatedMatches,
        List<WebSearchItem> results
) {
    public WebSearchResult {
        results = List.copyOf(results);
    }
}
