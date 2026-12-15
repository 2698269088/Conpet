package com.conpet.qqbot.qq;

public class QqApiException extends RuntimeException {
    private final int httpStatus;
    private final long errorCode;

    public QqApiException(String message) {
        this(message, -1, -1, null);
    }

    public QqApiException(String message, Throwable cause) {
        this(message, -1, -1, cause);
    }

    public QqApiException(String message, int httpStatus, long errorCode) {
        this(message, httpStatus, errorCode, null);
    }

    public QqApiException(String message, int httpStatus, long errorCode, Throwable cause) {
        super(message, cause);
        this.httpStatus = httpStatus;
        this.errorCode = errorCode;
    }

    public int httpStatus() {
        return httpStatus;
    }

    public long errorCode() {
        return errorCode;
    }
}
