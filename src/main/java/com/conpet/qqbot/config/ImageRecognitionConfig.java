package com.conpet.qqbot.config;

import java.util.Locale;

public record ImageRecognitionConfig(
        boolean enabled,
        int maxImages,
        int maxFileSizeMb,
        String modelApiKey,
        String modelBaseUrl,
        String modelName,
        boolean modelSupportsVision,
        String ocrApiKey,
        String ocrBaseUrl,
        String ocrProvider,
        String localTessdataPath,
        String localOcrLanguage,
        boolean localOcrAutoDownload,
        boolean thinkingEnabled,
        String thinkingFormat
) {
    public ImageRecognitionConfig(
            boolean enabled,
            int maxImages,
            int maxFileSizeMb,
            String modelApiKey,
            String modelBaseUrl,
            String modelName,
            boolean modelSupportsVision,
            String ocrApiKey,
            String ocrBaseUrl,
            String ocrProvider,
            String localTessdataPath,
            String localOcrLanguage,
            boolean localOcrAutoDownload
    ) {
        this(
                enabled, maxImages, maxFileSizeMb, modelApiKey, modelBaseUrl, modelName, modelSupportsVision,
                ocrApiKey, ocrBaseUrl, ocrProvider, localTessdataPath, localOcrLanguage, localOcrAutoDownload,
                false, "auto"
        );
    }
    public ImageRecognitionConfig(
            boolean enabled,
            int maxImages,
            int maxFileSizeMb,
            String modelApiKey,
            String modelBaseUrl,
            String modelName,
            boolean modelSupportsVision,
            String ocrApiKey,
            String ocrBaseUrl
    ) {
        this(
                enabled, maxImages, maxFileSizeMb, modelApiKey, modelBaseUrl, modelName, modelSupportsVision,
                ocrApiKey, ocrBaseUrl, "tesseract", ".", "chi_sim+eng", true, false, "auto"
        );
    }

    public ImageRecognitionConfig {
        if (maxImages < 1 || maxImages > 50) {
            throw new IllegalArgumentException("image.max-images 必须在 1～50 之间");
        }
        if (maxFileSizeMb < 1 || maxFileSizeMb > 32) {
            throw new IllegalArgumentException("image.max-file-size-mb 必须在 1～32 之间");
        }
        modelApiKey = modelApiKey == null ? "" : modelApiKey.strip();
        modelBaseUrl = normalizeBaseUrl(modelBaseUrl);
        modelName = modelName == null ? "" : modelName.strip();
        if (modelName.isBlank()) {
            throw new IllegalArgumentException("image.model.name 不能为空");
        }
        ocrApiKey = ocrApiKey == null ? "" : ocrApiKey.strip();
        ocrBaseUrl = normalizeBaseUrl(ocrBaseUrl);
        ocrProvider = ocrProvider == null ? "tesseract" : ocrProvider.strip().toLowerCase(Locale.ROOT);
        if (!"tesseract".equals(ocrProvider) && !"deepseek".equals(ocrProvider)) {
            throw new IllegalArgumentException("image.ocr.provider 仅支持 tesseract 或 deepseek");
        }
        localTessdataPath = localTessdataPath == null ? "" : localTessdataPath.strip();
        if (localTessdataPath.isBlank()) {
            throw new IllegalArgumentException("image.ocr.tessdata-path 不能为空");
        }
        localOcrLanguage = localOcrLanguage == null ? "" : localOcrLanguage.strip();
        if (!localOcrLanguage.matches("[A-Za-z0-9_]+(\\+[A-Za-z0-9_]+)*")) {
            throw new IllegalArgumentException("image.ocr.language 格式无效，例如 chi_sim+eng");
        }
        thinkingFormat = thinkingFormat == null ? "auto" : thinkingFormat.strip().toLowerCase(Locale.ROOT);
        if (!"auto".equals(thinkingFormat) && !"deepseek".equals(thinkingFormat) && !"openai".equals(thinkingFormat)) {
            throw new IllegalArgumentException("image.model.thinking-format 仅支持 auto、deepseek 或 openai");
        }
    }

    public static ImageRecognitionConfig disabled() {
        return new ImageRecognitionConfig(
                false,
                10,
                10,
                "",
                BotConfig.DEFAULT_DEEPSEEK_BASE_URL,
                "deepseek-flash",
                true,
                "",
                BotConfig.DEFAULT_DEEPSEEK_BASE_URL
        );
    }

    private static String normalizeBaseUrl(String baseUrl) {
        if (baseUrl == null || baseUrl.isBlank()) {
            throw new IllegalArgumentException("图片接口 Base URL 不能为空");
        }
        String normalized = baseUrl.strip();
        return normalized.endsWith("/") ? normalized.substring(0, normalized.length() - 1) : normalized;
    }
}
