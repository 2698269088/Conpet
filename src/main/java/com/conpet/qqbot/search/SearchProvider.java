package com.conpet.qqbot.search;

public enum SearchProvider {
    BOCHA("bocha"),
    DEEPSEEK("deepseek");

    private final String id;

    SearchProvider(String id) {
        this.id = id;
    }

    public String id() {
        return id;
    }
}
