package com.conpet.qqbot.image;

import com.conpet.qqbot.config.BotConfig;
import com.conpet.qqbot.config.ImageRecognitionConfig;
import com.fasterxml.jackson.databind.ObjectMapper;
import okhttp3.OkHttpClient;

import java.util.concurrent.TimeUnit;

public final class ChatModelFactory {
    private ChatModelFactory() {
    }

    public static ChatModelClient create(
            BotConfig config,
            OkHttpClient httpClient,
            ObjectMapper objectMapper
    ) {
        ImageRecognitionConfig image = config.image();
        if (image.modelApiKey().isBlank()) {
            return null;
        }
        OkHttpClient modelHttpClient = httpClient.newBuilder()
                .writeTimeout(config.runtime().modelTimeoutSeconds(), TimeUnit.SECONDS)
                .readTimeout(config.runtime().modelTimeoutSeconds(), TimeUnit.SECONDS)
                .callTimeout(config.runtime().modelTimeoutSeconds(), TimeUnit.SECONDS)
                .build();
        return new OpenAiChatModelClient(
                modelHttpClient,
                objectMapper,
                image.modelApiKey(),
                image.modelBaseUrl(),
                image.modelName(),
                image.modelSupportsVision(),
                image.thinkingEnabled(),
                image.thinkingFormat()
        );
    }
}
