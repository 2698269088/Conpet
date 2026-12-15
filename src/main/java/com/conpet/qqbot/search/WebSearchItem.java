package com.conpet.qqbot.search;

public record WebSearchItem(
        String title,
        String url,
        String snippet,
        String summary,
        String content,
        String siteName,
        String siteIcon,
        String sourceDate,
        Double relevanceScore,
        Integer authority
) {
}
