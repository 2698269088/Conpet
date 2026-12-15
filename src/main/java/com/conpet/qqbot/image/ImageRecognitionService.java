package com.conpet.qqbot.image;

import com.conpet.qqbot.model.MessageAttachment;

import java.util.List;

@FunctionalInterface
public interface ImageRecognitionService {
    String recognize(String prompt, List<MessageAttachment> attachments);

    default String recognize(String prompt, List<MessageAttachment> attachments, boolean thinkingEnabled) {
        return recognize(prompt, attachments);
    }

    default boolean available() {
        return true;
    }

    static ImageRecognitionService disabled(String reason) {
        return new ImageRecognitionService() {
            @Override
            public String recognize(String prompt, List<MessageAttachment> attachments) {
                return reason;
            }

            @Override
            public boolean available() {
                return false;
            }
        };
    }
}
