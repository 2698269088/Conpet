package com.conpet.qqbot.search;

public interface WebSearchClient {
    SearchProvider provider();

    WebSearchResult search(String query, int count, boolean includeDetails);

    default WebSearchResult search(String query) {
        return search(query, 10, false);
    }

    default WebSearchResult search(String query, int count) {
        return search(query, count, false);
    }
}
