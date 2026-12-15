package com.conpet.qqbot.image;

import com.conpet.qqbot.config.BotConfig;
import com.conpet.qqbot.config.ImageRecognitionConfig;
import com.fasterxml.jackson.databind.ObjectMapper;
import okhttp3.OkHttpClient;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;

class ImageRecognitionFactoryTest {
    @TempDir
    Path tempDir;

    @Test
    void createsLocalOcrByDefaultAndDeepSeekWhenSelected() {
        ImageRecognitionConfig localConfig = config("", "tesseract");
        ImageRecognitionConfig deepSeekConfig = config("deepseek-key", "deepseek");
        OkHttpClient httpClient = new OkHttpClient();
        ObjectMapper objectMapper = new ObjectMapper();

        OcrClient local = ImageRecognitionFactory.createOcrClient(localConfig, httpClient, objectMapper);
        OcrClient deepSeek = ImageRecognitionFactory.createOcrClient(deepSeekConfig, httpClient, objectMapper);

        assertInstanceOf(LocalTesseractOcrClient.class, local);
        assertInstanceOf(DeepSeekOcrClient.class, deepSeek);
    }

    @Test
    void deepSeekWithoutKeyHasNoCloudOcrClient() {
        OcrClient client = ImageRecognitionFactory.createOcrClient(
                config("", "deepseek"), new OkHttpClient(), new ObjectMapper()
        );
        assertNull(client);
    }

    private ImageRecognitionConfig config(String ocrKey, String provider) {
        return new ImageRecognitionConfig(
                true, 10, 10,
                "model-key", BotConfig.DEFAULT_DEEPSEEK_BASE_URL, "deepseek-flash", false,
                ocrKey, BotConfig.DEFAULT_DEEPSEEK_BASE_URL,
                provider, tempDir.resolve("tessdata").toString(), "chi_sim+eng", false
        );
    }
}
