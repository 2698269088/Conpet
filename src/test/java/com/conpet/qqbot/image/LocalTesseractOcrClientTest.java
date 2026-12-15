package com.conpet.qqbot.image;

import okhttp3.OkHttpClient;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LocalTesseractOcrClientTest {
    @TempDir
    Path tempDir;

    @Test
    void invalidImageFailsBeforeLanguageDownloadOrNativeCall() {
        LocalTesseractOcrClient client = new LocalTesseractOcrClient(
                new OkHttpClient(), tempDir.resolve("tessdata"), "chi_sim+eng", false
        );

        ImageRecognitionException error = assertThrows(
                ImageRecognitionException.class,
                () -> client.recognizeText(new DownloadedImage("bad.jpg", "image/jpeg", new byte[]{1, 2, 3}))
        );

        assertTrue(error.getMessage().contains("解码"));
    }
}
