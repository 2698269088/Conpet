package com.conpet.qqbot.model;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.List;

public record MessageElement(
        String messageIndex,
        int messageType,
        String content,
        String authorOpenid,
        String authorNickname,
        List<MessageAttachment> attachments,
        List<MessageElement> children
) {
    private static final int MAX_NESTING_DEPTH = 8;

    public MessageElement {
        attachments = List.copyOf(attachments);
        children = List.copyOf(children);
    }

    public static MessageElement fromJson(JsonNode data) {
        return fromJson(data, 0);
    }

    private static MessageElement fromJson(JsonNode data, int depth) {
        List<MessageAttachment> attachments = new ArrayList<>();
        for (JsonNode attachment : data.path("attachments")) {
            attachments.add(MessageAttachment.fromJson(attachment));
        }
        List<MessageElement> children = new ArrayList<>();
        if (depth < MAX_NESTING_DEPTH) {
            for (JsonNode child : data.path("msg_elements")) {
                children.add(fromJson(child, depth + 1));
            }
        }
        JsonNode author = data.path("author");
        String authorOpenid = author.path("member_openid").asText(author.path("id").asText(""));
        String authorNickname = author.path("member_nickname").asText(author.path("username").asText(""));
        return new MessageElement(
                data.path("msg_idx").asText(""),
                data.path("message_type").asInt(0),
                data.path("content").asText(""),
                authorOpenid,
                authorNickname,
                attachments,
                children
        );
    }

    public List<MessageElement> flatten() {
        List<MessageElement> elements = new ArrayList<>();
        addTo(elements);
        return List.copyOf(elements);
    }

    private void addTo(List<MessageElement> elements) {
        elements.add(this);
        for (MessageElement child : children) {
            child.addTo(elements);
        }
    }

    public List<MessageAttachment> images() {
        return attachments.stream().filter(MessageAttachment::isImage).toList();
    }
}
