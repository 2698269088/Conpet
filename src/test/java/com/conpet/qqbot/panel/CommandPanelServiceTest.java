package com.conpet.qqbot.panel;

import com.conpet.qqbot.config.BotConfig;
import com.conpet.qqbot.qq.QqApiClient;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import okhttp3.OkHttpClient;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CommandPanelServiceTest {
    private MockWebServer server;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private CommandPanelService service;

    @BeforeEach
    void setUp() throws Exception {
        server = new MockWebServer();
        server.start();
        BotConfig config = new BotConfig("app-id", "app-secret", Path.of("unused.db"), server.url("/").toString());
        QqApiClient apiClient = new QqApiClient(new OkHttpClient(), objectMapper, config, () -> "QQBot token");
        service = new CommandPanelService(apiClient, objectMapper);
    }

    @AfterEach
    void tearDown() throws Exception {
        server.shutdown();
    }

    @Test
    void missingPanelIsCreatedWithFiveCommands() throws Exception {
        server.enqueue(json("{\"records\":[],\"next_cursor\":\"\",\"is_end\":true}"));
        server.enqueue(json("{\"panel_id\":\"panel-created\"}"));

        service.synchronize();

        assertEquals(2, server.getRequestCount());
        server.takeRequest();
        RecordedRequest create = server.takeRequest();
        assertEquals("POST", create.getMethod());
        ObjectNode body = (ObjectNode) objectMapper.readTree(create.getBody().readUtf8());
        assertEquals("group", body.path("scope").asText());
        assertEquals("all", body.path("target_type").asText());
        assertEquals(5, body.path("panel").path("items").size());
        assertEquals(CommandPanelService.PANEL_REMARK, body.path("panel").path("remark").asText());
    }

    @Test
    void changedPanelIsUpdatedInsteadOfDuplicated() throws Exception {
        server.enqueue(json(listResponse(objectMapper.createArrayNode())));
        server.enqueue(json("{\"version\":2}"));

        service.synchronize();

        assertEquals(2, server.getRequestCount());
        server.takeRequest();
        RecordedRequest update = server.takeRequest();
        assertEquals("PUT", update.getMethod());
        assertEquals("/v2/panels/panel-1", update.getPath());
        assertEquals(5, objectMapper.readTree(update.getBody().readUtf8()).path("panel").path("items").size());
    }

    @Test
    void upToDatePanelDoesNotCauseWriteRequest() {
        server.enqueue(json(listResponse(desiredItems())));

        service.synchronize();

        assertEquals(1, server.getRequestCount());
    }

    private String listResponse(ArrayNode items) {
        ObjectNode panel = objectMapper.createObjectNode();
        panel.set("items", items);
        panel.put("remark", CommandPanelService.PANEL_REMARK);
        ObjectNode record = objectMapper.createObjectNode();
        record.put("panel_id", "panel-1");
        record.put("scope", "group");
        record.put("target_type", "all");
        record.set("panel", panel);
        ObjectNode response = objectMapper.createObjectNode();
        response.putArray("records").add(record);
        response.put("next_cursor", "");
        response.put("is_end", true);
        return response.toString();
    }

    private ArrayNode desiredItems() {
        ArrayNode items = objectMapper.createArrayNode();
        items.add(item("/帮助", "查看机器人功能"));
        items.add(item("/签到", "每日签到获得10积分"));
        items.add(item("/签到榜", "查看本群累计积分前10名"));
        items.add(item("/今日人品", "查看今日固定人品分数"));
        items.add(item("/识图", "识别图片内容或文字"));
        return items;
    }

    private ObjectNode item(String name, String description) {
        ObjectNode item = objectMapper.createObjectNode();
        item.put("type", "command");
        item.put("name", name);
        item.put("desc", description);
        item.put("only_admin", false);
        return item;
    }

    private static MockResponse json(String body) {
        return new MockResponse().setHeader("Content-Type", "application/json").setBody(body);
    }
}
