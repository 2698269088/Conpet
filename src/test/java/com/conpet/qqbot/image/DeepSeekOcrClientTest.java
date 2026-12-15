package com.conpet.qqbot.image;

import okhttp3.OkHttpClient;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DeepSeekOcrClientTest {
    private MockWebServer server;

    @BeforeEach
    void setUp() throws Exception {
        server = new MockWebServer();
        server.start();
    }

    @AfterEach
    void tearDown() throws Exception {
        server.shutdown();
    }

    @Test
    void uploadsMultipartFileAndJoinsPagesInOrder() throws Exception {
        server.enqueue(new MockResponse().setBody("\n\n{\"pages\":[{\"index\":1,\"text\":\"第二页\"},{\"index\":0,\"text\":\"第一页\"}]}"));
        DeepSeekOcrClient client = new DeepSeekOcrClient(
                new OkHttpClient(), new com.fasterxml.jackson.databind.ObjectMapper(), "ocr-key", server.url("/").toString()
        );

        String text = client.recognizeText(new DownloadedImage("photo.jpg", "image/jpeg", new byte[]{1, 2}));

        assertEquals("第一页\n\n第二页", text);
        RecordedRequest request = server.takeRequest();
        assertEquals("/v1/tools/ocr", request.getPath());
        assertEquals("Bearer ocr-key", request.getHeader("Authorization"));
        assertTrue(request.getHeader("Content-Type").startsWith("multipart/form-data"));
        String body = request.getBody().readUtf8();
        assertTrue(body.contains("name=\"purpose\""));
        assertTrue(body.contains("text_recognition"));
        assertTrue(body.contains("filename=\"photo.jpg\""));
    }
}
