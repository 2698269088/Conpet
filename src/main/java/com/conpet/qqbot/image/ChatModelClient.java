package com.conpet.qqbot.image;

import java.util.List;

public interface ChatModelClient {
    boolean supportsVision();

    String chatWithImages(String prompt, List<DownloadedImage> images);

    default String chatWithImages(String prompt, List<DownloadedImage> images, boolean thinkingEnabled) {
        return chatWithImages(prompt, images);
    }

    String chatWithText(String prompt);

    default String chatWithSystem(String systemPrompt, String userPrompt) {
        return chatWithText("系统要求：" + systemPrompt + "\n\n" + userPrompt);
    }

    default String chatWithText(String prompt, boolean thinkingEnabled) {
        return chatWithText(prompt);
    }

    default String chatWithSystem(String systemPrompt, String userPrompt, boolean thinkingEnabled) {
        return chatWithSystem(systemPrompt, userPrompt);
    }
}
