package com.conpet.qqbot.panel;

import com.conpet.qqbot.command.CommandPanelItem;
import com.conpet.qqbot.qq.QqApiClient;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

public final class CommandPanelService {
    static final String PANEL_REMARK = "conpet-group-commands-v1";
    private static final Logger log = LoggerFactory.getLogger(CommandPanelService.class);

    private final QqApiClient apiClient;
    private final ObjectMapper objectMapper;
    private final List<CommandPanelItem> commandItems;

    public CommandPanelService(QqApiClient apiClient, ObjectMapper objectMapper) {
        this(apiClient, objectMapper, List.of(
                new CommandPanelItem("/帮助", "查看机器人功能", false),
                new CommandPanelItem("/签到", "每日签到获得10积分", false),
                new CommandPanelItem("/签到榜", "查看本群累计积分前10名", false),
                new CommandPanelItem("/今日人品", "查看今日固定人品分数", false),
                new CommandPanelItem("/识图", "识别图片内容或文字", false)
        ));
    }

    public CommandPanelService(
            QqApiClient apiClient,
            ObjectMapper objectMapper,
            List<CommandPanelItem> commandItems
    ) {
        this.apiClient = apiClient;
        this.objectMapper = objectMapper;
        this.commandItems = List.copyOf(commandItems);
    }

    public void synchronize() {
        ArrayNode desiredItems = desiredItems();
        List<JsonNode> panels = apiClient.listGroupPanels();
        for (JsonNode record : panels) {
            JsonNode panel = record.path("panel");
            if (!"all".equals(record.path("target_type").asText())
                    || !PANEL_REMARK.equals(panel.path("remark").asText())) {
                continue;
            }
            String panelId = record.path("panel_id").asText();
            if (!desiredItems.equals(panel.path("items"))) {
                apiClient.updateGroupPanel(panelId, desiredItems, PANEL_REMARK);
                log.info("已更新 QQ 群指令面板：{}", panelId);
            } else {
                log.info("QQ 群指令面板已是最新：{}", panelId);
            }
            return;
        }

        String panelId = apiClient.createGroupPanel(desiredItems, PANEL_REMARK);
        log.info("已创建 QQ 群指令面板：{}", panelId);
    }

    private ArrayNode desiredItems() {
        ArrayNode items = objectMapper.createArrayNode();
        for (CommandPanelItem command : commandItems) {
            items.add(item(command));
        }
        return items;
    }

    private ObjectNode item(CommandPanelItem command) {
        ObjectNode item = item(command.name(), command.description());
        item.put("only_admin", command.adminOnly());
        return item;
    }

    private ObjectNode item(String name, String description) {
        ObjectNode item = objectMapper.createObjectNode();
        item.put("type", "command");
        item.put("name", name);
        item.put("desc", description);
        item.put("only_admin", false);
        return item;
    }
}
