package com.conpet.qqbot.search;

public final class SearchApiException extends RuntimeException {
    private final String provider;
    private final int httpStatus;
    private final String errorCode;

    public SearchApiException(String provider, String message) {
        this(provider, message, -1, "", null);
    }

    public SearchApiException(String provider, String message, Throwable cause) {
        this(provider, message, -1, "", cause);
    }

    public SearchApiException(String provider, String message, int httpStatus, String errorCode) {
        this(provider, message, httpStatus, errorCode, null);
    }

    public SearchApiException(String provider, String message, int httpStatus, String errorCode, Throwable cause) {
        super(message, cause);
        this.provider = provider;
        this.httpStatus = httpStatus;
        this.errorCode = errorCode;
    }

    public String provider() {
        return provider;
    }

    public int httpStatus() {
        return httpStatus;
    }

    public String errorCode() {
        return errorCode;
    }
}
