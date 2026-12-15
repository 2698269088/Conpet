package com.conpet.qqbot.search;

public enum BochaFreshness {
    NO_LIMIT("noLimit"),
    ONE_DAY("oneDay"),
    ONE_WEEK("oneWeek"),
    ONE_MONTH("oneMonth"),
    ONE_YEAR("oneYear");

    private final String apiValue;

    BochaFreshness(String apiValue) {
        this.apiValue = apiValue;
    }

    String apiValue() {
        return apiValue;
    }
}
