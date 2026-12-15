package com.conpet.qqbot.image;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

import java.io.IOException;
import java.util.List;

public final class OpenAiChatModelClient implements ChatModelClient {
    private static final MediaType JSON = MediaType.get("application/json; charset=utf-8");

    private final OkHttpClient httpClient;
    private final ObjectMapper objectMapper;
    private final String apiKey;
    private final String baseUrl;
    private final String model;
    private final boolean supportsVision;
    private final boolean thinkingEnabled;
    private final String thinkingFormat;

    public OpenAiChatModelClient(
            OkHttpClient httpClient,
            ObjectMapper objectMapper,
            String apiKey,
            String baseUrl,
            String model,
            boolean supportsVision
    ) {
        this(httpClient, objectMapper, apiKey, baseUrl, model, supportsVision, false, "auto");
    }

    public OpenAiChatModelClient(
            OkHttpClient httpClient,
            ObjectMapper objectMapper,
            String apiKey,
            String baseUrl,
            String model,
            boolean supportsVision,
            boolean thinkingEnabled,
            String thinkingFormat
    ) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalArgumentException("图片模型 API Key 不能为空");
        }
        this.httpClient = httpClient;
        this.objectMapper = objectMapper;
        this.apiKey = apiKey;
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.model = model;
        this.supportsVision = supportsVision;
        this.thinkingEnabled = thinkingEnabled;
        this.thinkingFormat = thinkingFormat;
    }

    @Override
    public boolean supportsVision() {
        return supportsVision;
    }

    @Override
    public String chatWithImages(String prompt, List<DownloadedImage> images) {
        return chatWithImages(prompt, images, thinkingEnabled);
    }

    @Override
    public String chatWithImages(String prompt, List<DownloadedImage> images, boolean thinking) {
        if (!supportsVision) {
            throw new ImageRecognitionException("当前模型未启用图片输入");
        }
        ObjectNode payload = basePayload(thinking);
        ArrayNode messages = payload.putArray("messages");
        messages.addObject().put("role", "system").put("content",
                "你是图片理解助手。根据用户问题分析图片，不要编造无法看清的细节。");
        ObjectNode user = messages.addObject().put("role", "user");
        ArrayNode content = user.putArray("content");
        content.addObject().put("type", "text").put("text", prompt);
        for (DownloadedImage image : images) {
            ObjectNode imageBlock = content.addObject().put("type", "image_url");
            imageBlock.putObject("image_url").put("url", image.dataUrl());
        }
        return execute(payload);
    }

    @Override
    public String chatWithText(String prompt) {
        return chatWithText(prompt, thinkingEnabled);
    }

    @Override
    public String chatWithText(String prompt, boolean thinking) {
        ObjectNode payload = basePayload(thinking);
        ArrayNode messages = payload.putArray("messages");
        messages.addObject().put("role", "system").put("content",
                "你是图片文字理解助手。根据用户问题和 OCR 文字回答，注意 OCR 可能存在错字或遗漏。");
        messages.addObject().put("role", "user").put("content", prompt);
        return execute(payload);
    }

    @Override
    public String chatWithSystem(String systemPrompt, String userPrompt) {
        return chatWithSystem(systemPrompt, userPrompt, thinkingEnabled);
    }

    @Override
    public String chatWithSystem(String systemPrompt, String userPrompt, boolean thinking) {
        ObjectNode payload = basePayload(thinking);
        ArrayNode messages = payload.putArray("messages");
        messages.addObject().put("role", "system").put("content", systemPrompt);
        messages.addObject().put("role", "user").put("content", userPrompt);
        return execute(payload);
    }

    private ObjectNode basePayload(boolean thinking) {
        ObjectNode payload = objectMapper.createObjectNode();
        payload.put("model", model);
        payload.put("stream", false);
        payload.put("max_tokens", 2000);
        ModelThinking.apply(payload, thinking, thinkingFormat, model, baseUrl);
        return payload;
    }

    private String execute(ObjectNode payload) {
        Request request = new Request.Builder()
                .url(baseUrl + "/chat/completions")
                .header("Authorization", "Bearer " + apiKey)
                .header("Content-Type", "application/json")
                .post(RequestBody.create(payload.toString(), JSON))
                .build();
        try (Response response = httpClient.newCall(request).execute()) {
            String body = response.body() == null ? "" : response.body().string();
            JsonNode json = body.isBlank() ? objectMapper.createObjectNode() : objectMapper.readTree(body);
            if (!response.isSuccessful() || json.has("error")) {
                JsonNode error = json.path("error");
                String message = error.path("message").asText(json.path("message").asText("未知错误"));
                throw new ImageRecognitionException(
                        "模型接口调用失败，HTTP " + response.code() + "：" + message
                );
            }
            JsonNode content = json.path("choices").path(0).path("message").path("content");
            String answer = content.isArray() ? joinContent(content) : content.asText("");
            if (answer.isBlank()) {
                throw new ImageRecognitionException("模型没有返回有效回答");
            }
            return answer.strip();
        } catch (IOException e) {
            throw new ImageRecognitionException("调用模型接口时发生网络或响应解析错误", e);
        }
    }

    private static String joinContent(JsonNode content) {
        StringBuilder answer = new StringBuilder();
        for (JsonNode block : content) {
            answer.append(block.path("text").asText(""));
        }
        return answer.toString();
    }
}
