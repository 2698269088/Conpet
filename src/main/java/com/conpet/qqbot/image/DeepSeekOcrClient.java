package com.conpet.qqbot.image;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class DeepSeekOcrClient implements OcrClient {
    private final OkHttpClient httpClient;
    private final ObjectMapper objectMapper;
    private final String apiKey;
    private final String baseUrl;

    public DeepSeekOcrClient(
            OkHttpClient httpClient,
            ObjectMapper objectMapper,
            String apiKey,
            String baseUrl
    ) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalArgumentException("DeepSeek OCR API Key 不能为空");
        }
        this.httpClient = httpClient;
        this.objectMapper = objectMapper;
        this.apiKey = apiKey;
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
    }

    @Override
    public String recognizeText(DownloadedImage image) {
        RequestBody fileBody = RequestBody.create(image.data(), MediaType.get(image.mediaType()));
        MultipartBody multipart = new MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("purpose", "text_recognition")
                .addFormDataPart("file", image.filename(), fileBody)
                .build();
        Request request = new Request.Builder()
                .url(baseUrl + "/v1/tools/ocr")
                .header("Authorization", "Bearer " + apiKey)
                .post(multipart)
                .build();
        try (Response response = httpClient.newCall(request).execute()) {
            String body = response.body() == null ? "" : response.body().string();
            JsonNode json = body.isBlank() ? objectMapper.createObjectNode() : objectMapper.readTree(body);
            if (!response.isSuccessful() || json.has("error")) {
                String message = json.path("error").path("message").asText("未知错误");
                throw new ImageRecognitionException("DeepSeek OCR 调用失败，HTTP " + response.code() + "：" + message);
            }
            List<JsonNode> pages = new ArrayList<>();
            json.path("pages").forEach(pages::add);
            pages.sort(Comparator.comparingInt(page -> page.path("index").asInt()));
            StringBuilder text = new StringBuilder();
            for (JsonNode page : pages) {
                if (!text.isEmpty()) {
                    text.append("\n\n");
                }
                text.append(page.path("text").asText(""));
            }
            return text.toString().strip();
        } catch (IOException e) {
            throw new ImageRecognitionException("调用 DeepSeek OCR 时发生网络或响应解析错误", e);
        }
    }
}
