package com.conpet.qqbot.image;

public class ImageRecognitionException extends RuntimeException {
    public ImageRecognitionException(String message) {
        super(message);
    }

    public ImageRecognitionException(String message, Throwable cause) {
        super(message, cause);
    }
}
