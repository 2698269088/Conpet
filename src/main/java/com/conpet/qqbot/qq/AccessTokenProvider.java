package com.conpet.qqbot.qq;

import com.conpet.qqbot.config.BotConfig;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

import java.io.IOException;
import java.time.Clock;
import java.time.Instant;

public final class AccessTokenProvider implements AccessTokenSupplier {
    private static final MediaType JSON = MediaType.get("application/json; charset=utf-8");

    private final OkHttpClient httpClient;
    private final ObjectMapper objectMapper;
    private final BotConfig config;
    private final Clock clock;

    private volatile String accessToken;
    private volatile Instant refreshAfter = Instant.EPOCH;

    public AccessTokenProvider(OkHttpClient httpClient, ObjectMapper objectMapper, BotConfig config, Clock clock) {
        this.httpClient = httpClient;
        this.objectMapper = objectMapper;
        this.config = config;
        this.clock = clock;
    }

    @Override
    public String authorization() {
        return "QQBot " + accessToken();
    }

    public String accessToken() {
        String current = accessToken;
        if (current != null && clock.instant().isBefore(refreshAfter)) {
            return current;
        }
        synchronized (this) {
            current = accessToken;
            if (current != null && clock.instant().isBefore(refreshAfter)) {
                return current;
            }
            return requestAccessToken();
        }
    }

    private String requestAccessToken() {
        ObjectNode payload = objectMapper.createObjectNode();
        payload.put("appId", config.appId());
        payload.put("clientSecret", config.appSecret());

        Request request = new Request.Builder()
                .url(config.apiBaseUrl() + "/app/getAppAccessToken")
                .post(RequestBody.create(payload.toString(), JSON))
                .build();

        try (Response response = httpClient.newCall(request).execute()) {
            String body = response.body() == null ? "" : response.body().string();
            if (!response.isSuccessful()) {
                throw new QqApiException("获取 AccessToken 失败，HTTP " + response.code(), response.code(), -1);
            }
            JsonNode json = body.isBlank() ? objectMapper.createObjectNode() : objectMapper.readTree(body);
            if (json.has("code") && json.path("code").asLong() != 0) {
                long code = json.path("code").asLong();
                throw new QqApiException(
                        "获取 AccessToken 失败，错误码 " + code + "：" + json.path("message").asText("未知错误"),
                        response.code(),
                        code
                );
            }
            String token = json.path("access_token").asText("");
            long expiresIn = json.path("expires_in").asLong(0);
            if (token.isBlank() || expiresIn <= 0) {
                throw new QqApiException("获取 AccessToken 失败：响应缺少有效凭证或有效期");
            }

            long safetySeconds = Math.min(60, Math.max(1, expiresIn / 10));
            long cacheSeconds = Math.max(1, expiresIn - safetySeconds);
            accessToken = token;
            refreshAfter = clock.instant().plusSeconds(cacheSeconds);
            return token;
        } catch (IOException e) {
            throw new QqApiException("获取 AccessToken 时发生网络错误", e);
        }
    }
}
