package com.conpet.qqbot.qq;

import com.conpet.qqbot.config.BotConfig;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

public final class QqApiClient {
    private static final MediaType JSON = MediaType.get("application/json; charset=utf-8");

    private final OkHttpClient httpClient;
    private final ObjectMapper objectMapper;
    private final String apiBaseUrl;
    private final AccessTokenSupplier tokenSupplier;

    public QqApiClient(
            OkHttpClient httpClient,
            ObjectMapper objectMapper,
            BotConfig config,
            AccessTokenSupplier tokenSupplier
    ) {
        this.httpClient = httpClient;
        this.objectMapper = objectMapper;
        this.apiBaseUrl = config.apiBaseUrl();
        this.tokenSupplier = tokenSupplier;
    }

    public String gatewayUrl() {
        JsonNode response = execute(new Request.Builder().url(apiBaseUrl + "/gateway").get().build());
        String url = response.path("url").asText("");
        if (url.isBlank()) {
            throw new QqApiException("获取 WebSocket Gateway 失败：响应缺少 url");
        }
        return url;
    }

    public void postGroupMarkdown(String groupOpenid, String messageId, String markdown) {
        ObjectNode payload = objectMapper.createObjectNode();
        payload.put("msg_type", 2);
        payload.putObject("markdown").put("content", markdown);
        payload.put("msg_id", messageId);
        payload.put("msg_seq", 1);

        String url = apiBaseUrl + "/v2/groups/" + pathSegment(groupOpenid) + "/messages";
        execute(new Request.Builder().url(url).post(jsonBody(payload)).build());
    }

    public List<JsonNode> listGroupPanels() {
        List<JsonNode> records = new ArrayList<>();
        String cursor = null;
        do {
            HttpUrl.Builder url = HttpUrl.get(apiBaseUrl + "/v2/panels").newBuilder()
                    .addQueryParameter("scope", "group")
                    .addQueryParameter("limit", "50");
            if (cursor != null && !cursor.isBlank()) {
                url.addQueryParameter("cursor", cursor);
            }
            JsonNode response = execute(new Request.Builder().url(url.build()).get().build());
            response.path("records").forEach(records::add);
            cursor = response.path("next_cursor").asText("");
            if (response.path("is_end").asBoolean(true)) {
                break;
            }
        } while (!cursor.isBlank());
        return records;
    }

    public String createGroupPanel(ArrayNode items, String remark) {
        ObjectNode panel = objectMapper.createObjectNode();
        panel.set("items", items);
        panel.put("remark", remark);

        ObjectNode payload = objectMapper.createObjectNode();
        payload.put("scope", "group");
        payload.put("target_type", "all");
        payload.set("panel", panel);

        JsonNode response = execute(new Request.Builder()
                .url(apiBaseUrl + "/v2/panels")
                .post(jsonBody(payload))
                .build());
        String panelId = response.path("panel_id").asText("");
        if (panelId.isBlank()) {
            throw new QqApiException("创建群指令面板失败：响应缺少 panel_id");
        }
        return panelId;
    }

    public void updateGroupPanel(String panelId, ArrayNode items, String remark) {
        ObjectNode panel = objectMapper.createObjectNode();
        panel.set("items", items);
        panel.put("remark", remark);
        ObjectNode payload = objectMapper.createObjectNode();
        payload.set("panel", panel);

        execute(new Request.Builder()
                .url(apiBaseUrl + "/v2/panels/" + pathSegment(panelId))
                .put(jsonBody(payload))
                .build());
    }

    private RequestBody jsonBody(JsonNode payload) {
        return RequestBody.create(payload.toString(), JSON);
    }

    private JsonNode execute(Request request) {
        Request authenticated = request.newBuilder()
                .header("Authorization", tokenSupplier.authorization())
                .header("Accept", "application/json")
                .build();
        try (Response response = httpClient.newCall(authenticated).execute()) {
            String body = response.body() == null ? "" : response.body().string();
            JsonNode json = body.isBlank() ? objectMapper.createObjectNode() : objectMapper.readTree(body);
            long errorCode = errorCode(json);
            if (errorCode == 40054005) {
                return json;
            }
            if (!response.isSuccessful() || errorCode != 0) {
                String message = json.path("message").asText("未知错误");
                throw new QqApiException(
                        "QQ OpenAPI 调用失败，HTTP " + response.code() + "，错误码 " + errorCode + "：" + message,
                        response.code(),
                        errorCode
                );
            }
            return json;
        } catch (IOException e) {
            throw new QqApiException("调用 QQ OpenAPI 时发生网络错误", e);
        }
    }

    private static long errorCode(JsonNode json) {
        if (json.has("err_code")) {
            return json.path("err_code").asLong();
        }
        if (json.has("code")) {
            return json.path("code").asLong();
        }
        return 0;
    }

    private static String pathSegment(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }
}
