package com.conpet.qqbot.config;

public record SearchSettings(
        String defaultProvider,
        boolean fallbackEnabled,
        int resultCount
) {
    public static SearchSettings defaults() {
        return new SearchSettings("bocha", true, 5);
    }
}
