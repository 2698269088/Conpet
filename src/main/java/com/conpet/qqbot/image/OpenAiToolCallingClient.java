package com.conpet.qqbot.image;

import com.conpet.qqbot.resilience.ResilientExecutor;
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
import java.util.ArrayList;
import java.util.List;

public final class OpenAiToolCallingClient implements ToolCallingClient {
    private static final MediaType JSON = MediaType.get("application/json; charset=utf-8");
    private final OkHttpClient httpClient;
    private final ObjectMapper objectMapper;
    private final String apiKey;
    private final String baseUrl;
    private final String model;
    private final ResilientExecutor resilient;
    private final boolean thinkingEnabled;
    private final String thinkingFormat;

    public OpenAiToolCallingClient(
            OkHttpClient httpClient,
            ObjectMapper objectMapper,
            String apiKey,
            String baseUrl,
            String model,
            ResilientExecutor resilient
    ) {
        this(httpClient, objectMapper, apiKey, baseUrl, model, resilient, false, "auto");
    }

    public OpenAiToolCallingClient(
            OkHttpClient httpClient,
            ObjectMapper objectMapper,
            String apiKey,
            String baseUrl,
            String model,
            ResilientExecutor resilient,
            boolean thinkingEnabled,
            String thinkingFormat
    ) {
        this.httpClient = httpClient;
        this.objectMapper = objectMapper;
        this.apiKey = apiKey;
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.model = model;
        this.resilient = resilient;
        this.thinkingEnabled = thinkingEnabled;
        this.thinkingFormat = thinkingFormat;
    }

    @Override
    public ToolModelResponse complete(ArrayNode messages, boolean toolsEnabled) {
        return complete(messages, toolsEnabled, thinkingEnabled);
    }

    @Override
    public ToolModelResponse complete(ArrayNode messages, boolean toolsEnabled, boolean thinking) {
        ObjectNode payload = objectMapper.createObjectNode();
        payload.put("model", model);
        payload.put("stream", false);
        payload.put("max_tokens", 2000);
        payload.set("messages", messages.deepCopy());
        ModelThinking.apply(payload, thinking, thinkingFormat, model, baseUrl);
        if (toolsEnabled) {
            payload.set("tools", availableTools());
        }
        return resilient.execute("model", () -> execute(payload, toolsEnabled));
    }

    private ToolModelResponse execute(ObjectNode payload, boolean toolsEnabled) {
        Request request = new Request.Builder()
                .url(baseUrl + "/chat/completions")
                .header("Authorization", "Bearer " + apiKey)
                .post(RequestBody.create(payload.toString(), JSON))
                .build();
        try (Response response = httpClient.newCall(request).execute()) {
            String body = response.body() == null ? "" : response.body().string();
            JsonNode json = body.isBlank() ? objectMapper.createObjectNode() : objectMapper.readTree(body);
            if (!response.isSuccessful() || json.has("error")) {
                if (toolsEnabled && response.code() == 400) {
                    throw new ToolNotSupportedException("模型不支持 tools");
                }
                throw new ImageRecognitionException("模型接口调用失败，HTTP " + response.code());
            }
            JsonNode message = json.path("choices").path(0).path("message");
            List<ToolCall> calls = new ArrayList<>();
            for (JsonNode call : message.path("tool_calls")) {
                JsonNode function = call.path("function");
                JsonNode arguments;
                try {
                    arguments = objectMapper.readTree(function.path("arguments").asText("{}"));
                } catch (Exception e) {
                    arguments = objectMapper.createObjectNode();
                }
                calls.add(new ToolCall(call.path("id").asText(), function.path("name").asText(), arguments));
            }
            return new ToolModelResponse(message.path("content").asText(""), calls, message.deepCopy());
        } catch (IOException e) {
            throw new ImageRecognitionException("调用模型接口时发生网络或响应解析错误", e);
        }
    }

    private ArrayNode availableTools() {
        ArrayNode tools = objectMapper.createArrayNode();
        ObjectNode searchTool = tools.addObject().put("type", "function");
        ObjectNode searchFunction = searchTool.putObject("function");
        searchFunction.put("name", "web_search");
        searchFunction.put("description", "当问题需要最新信息、新闻、实时数据或网页资料时搜索互联网");
        ObjectNode searchParameters = searchFunction.putObject("parameters");
        searchParameters.put("type", "object");
        searchParameters.putObject("properties").putObject("query")
                .put("type", "string").put("description", "不超过128字的搜索词");
        searchParameters.putArray("required").add("query");

        ObjectNode fetchTool = tools.addObject().put("type", "function");
        ObjectNode fetchFunction = fetchTool.putObject("function");
        fetchFunction.put("name", "web_fetch");
        fetchFunction.put("description", "抓取并解析用户提供的网页链接，提取正文和图片信息");
        ObjectNode fetchParameters = fetchFunction.putObject("parameters");
        fetchParameters.put("type", "object");
        fetchParameters.putObject("properties").putObject("url")
                .put("type", "string").put("description", "http 或 https 网页链接");
        fetchParameters.putArray("required").add("url");
        return tools;
    }
}
