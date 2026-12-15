package com.conpet.qqbot.search;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

import java.io.IOException;

final class JsonHttpClient {
    private static final MediaType JSON = MediaType.get("application/json; charset=utf-8");

    private final OkHttpClient httpClient;
    private final ObjectMapper objectMapper;

    JsonHttpClient(OkHttpClient httpClient, ObjectMapper objectMapper) {
        this.httpClient = httpClient;
        this.objectMapper = objectMapper;
    }

    JsonNode post(String provider, String url, String apiKey, JsonNode payload) {
        Request request = new Request.Builder()
                .url(url)
                .header("Authorization", "Bearer " + apiKey)
                .header("Accept", "application/json")
                .post(RequestBody.create(payload.toString(), JSON))
                .build();
        try (Response response = httpClient.newCall(request).execute()) {
            String body = response.body() == null ? "" : response.body().string();
            JsonNode json = body.isBlank() ? objectMapper.createObjectNode() : objectMapper.readTree(body);
            if (!response.isSuccessful()) {
                throw failure(provider, response.code(), json);
            }
            if (body.isBlank()) {
                throw new SearchApiException(provider, provider + " 搜索接口返回了空响应", response.code(), "");
            }
            return json;
        } catch (IOException e) {
            throw new SearchApiException(provider, provider + " 搜索接口网络请求或响应解析失败", e);
        }
    }

    private static SearchApiException failure(String provider, int httpStatus, JsonNode json) {
        JsonNode error = json.path("error");
        String message = error.path("message").asText("");
        if (message.isBlank()) {
            message = json.path("message").asText("");
        }
        if (message.isBlank()) {
            message = json.path("msg").asText("未知错误");
        }
        String code = error.path("code").asText("");
        if (code.isBlank() && json.has("code")) {
            code = json.path("code").asText();
        }
        return new SearchApiException(
                provider,
                provider + " 搜索接口调用失败，HTTP " + httpStatus + "：" + message,
                httpStatus,
                code
        );
    }
}
