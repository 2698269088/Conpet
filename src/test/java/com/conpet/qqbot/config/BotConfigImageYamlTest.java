package com.conpet.qqbot.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BotConfigImageYamlTest {
    @TempDir
    Path tempDir;

    @Test
    void loadsImageModelAndOcrConfiguration() throws Exception {
        Path file = write("""
                qq:
                  app-id: "app"
                  app-secret: "secret"
                image:
                  enabled: true
                  max-images: 12
                  max-file-size-mb: 8
                  model:
                    api-key: "model-key"
                    base-url: "https://model.example/"
                    name: "text-or-vision-model"
                    supports-vision: false
                    thinking-enabled: true
                    thinking-format: "deepseek"
                  ocr:
                    provider: "deepseek"
                    api-key: "ocr-key"
                    base-url: "https://ocr.example/"
                    tessdata-path: "./custom-tessdata"
                    language: "eng"
                    auto-download: false
                """);

        ImageRecognitionConfig image = BotConfig.load(file, Map.of()).image();

        assertTrue(image.enabled());
        assertEquals(12, image.maxImages());
        assertEquals(8, image.maxFileSizeMb());
        assertEquals("model-key", image.modelApiKey());
        assertEquals("https://model.example", image.modelBaseUrl());
        assertEquals("text-or-vision-model", image.modelName());
        assertFalse(image.modelSupportsVision());
        assertTrue(image.thinkingEnabled());
        assertEquals("deepseek", image.thinkingFormat());
        assertEquals("deepseek", image.ocrProvider());
        assertEquals("ocr-key", image.ocrApiKey());
        assertEquals("https://ocr.example", image.ocrBaseUrl());
        assertEquals("./custom-tessdata", image.localTessdataPath());
        assertEquals("eng", image.localOcrLanguage());
        assertFalse(image.localOcrAutoDownload());
    }

    @Test
    void omittedImageSectionIsDisabledAndKeysDefaultToDeepSeekSearchKey() throws Exception {
        Path disabledFile = write("""
                qq:
                  app-id: "app"
                  app-secret: "secret"
                """);
        assertFalse(BotConfig.load(disabledFile, Map.of()).image().enabled());

        Path fallbackFile = write("""
                qq:
                  app-id: "app"
                  app-secret: "secret"
                search:
                  deepseek:
                    api-key: "shared-key"
                image:
                  enabled: true
                """);
        ImageRecognitionConfig image = BotConfig.load(fallbackFile, Map.of()).image();
        assertEquals("shared-key", image.modelApiKey());
        assertEquals("shared-key", image.ocrApiKey());
        assertEquals("tesseract", image.ocrProvider());
        assertEquals(".", image.localTessdataPath());
        assertEquals("chi_sim+eng", image.localOcrLanguage());
        assertTrue(image.localOcrAutoDownload());
        assertFalse(image.thinkingEnabled());
        assertEquals("auto", image.thinkingFormat());
        assertEquals(10, image.maxImages());
    }

    private Path write(String content) throws Exception {
        Path file = Files.createTempFile(tempDir, "image", ".yml");
        Files.writeString(file, content);
        return file;
    }
}
