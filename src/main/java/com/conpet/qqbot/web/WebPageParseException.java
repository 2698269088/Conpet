package com.conpet.qqbot.web;

public class WebPageParseException extends RuntimeException {
    public WebPageParseException(String message) {
        super(message);
    }

    public WebPageParseException(String message, Throwable cause) {
        super(message, cause);
    }
}
