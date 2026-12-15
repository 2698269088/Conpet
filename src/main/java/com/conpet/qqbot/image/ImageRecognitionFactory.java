package com.conpet.qqbot.image;

import com.conpet.qqbot.config.BotConfig;
import com.conpet.qqbot.config.ImageRecognitionConfig;
import com.fasterxml.jackson.databind.ObjectMapper;
import okhttp3.OkHttpClient;

import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

public final class ImageRecognitionFactory {
    private ImageRecognitionFactory() {
    }

    public static ImageRecognitionService create(
            BotConfig config,
            OkHttpClient httpClient,
            ObjectMapper objectMapper
    ) {
        ImageRecognitionConfig image = config.image();
        if (!image.enabled()) {
            return ImageRecognitionService.disabled("图片识别功能当前未启用，请在 application.yml 中开启 image.enabled。");
        }
        if (image.modelApiKey().isBlank()) {
            return ImageRecognitionService.disabled("图片识别功能尚未配置模型 API Key。");
        }

        OkHttpClient imageHttpClient = httpClient.newBuilder()
                .writeTimeout(config.runtime().modelTimeoutSeconds(), TimeUnit.SECONDS)
                .readTimeout(config.runtime().modelTimeoutSeconds(), TimeUnit.SECONDS)
                .callTimeout(config.runtime().modelTimeoutSeconds(), TimeUnit.SECONDS)
                .build();
        ImageDownloader downloader = new ImageDownloader(imageHttpClient, image.maxFileSizeMb());
        ChatModelClient modelClient = new OpenAiChatModelClient(
                imageHttpClient,
                objectMapper,
                image.modelApiKey(),
                image.modelBaseUrl(),
                image.modelName(),
                image.modelSupportsVision(),
                image.thinkingEnabled(),
                image.thinkingFormat()
        );
        OcrClient ocrClient = createOcrClient(image, imageHttpClient, objectMapper);
        return new DefaultImageRecognitionService(downloader, modelClient, ocrClient, image.maxImages());
    }

    static OcrClient createOcrClient(
            ImageRecognitionConfig image,
            OkHttpClient httpClient,
            ObjectMapper objectMapper
    ) {
        if ("deepseek".equals(image.ocrProvider())) {
            return image.ocrApiKey().isBlank() ? null : new DeepSeekOcrClient(
                    httpClient,
                    objectMapper,
                    image.ocrApiKey(),
                    image.ocrBaseUrl()
            );
        }
        return new LocalTesseractOcrClient(
                httpClient,
                Path.of(image.localTessdataPath()),
                image.localOcrLanguage(),
                image.localOcrAutoDownload()
        );
    }
}
