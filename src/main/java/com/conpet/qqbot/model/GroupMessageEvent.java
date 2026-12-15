package com.conpet.qqbot.model;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

public record GroupMessageEvent(
        String id,
        String groupOpenid,
        String memberOpenid,
        String nickname,
        String content,
        boolean atMessage,
        List<MessageAttachment> attachments,
        int messageType,
        String referenceMessageIndex,
        List<MessageElement> messageElements,
        String memberRole
) {
    public GroupMessageEvent {
        attachments = List.copyOf(attachments);
        messageElements = List.copyOf(messageElements);
    }

    public GroupMessageEvent(
            String id,
            String groupOpenid,
            String memberOpenid,
            String nickname,
            String content,
            boolean atMessage,
            List<MessageAttachment> attachments
    ) {
        this(id, groupOpenid, memberOpenid, nickname, content, atMessage, attachments, 0, "", List.of(), "member");
    }

    public GroupMessageEvent(
            String id,
            String groupOpenid,
            String memberOpenid,
            String nickname,
            String content,
            boolean atMessage,
            List<MessageAttachment> attachments,
            int messageType,
            String referenceMessageIndex,
            List<MessageElement> messageElements
    ) {
        this(id, groupOpenid, memberOpenid, nickname, content, atMessage, attachments,
                messageType, referenceMessageIndex, messageElements, "member");
    }

    public GroupMessageEvent(
            String id,
            String groupOpenid,
            String memberOpenid,
            String nickname,
            String content,
            boolean atMessage
    ) {
        this(id, groupOpenid, memberOpenid, nickname, content, atMessage, List.of());
    }

    public List<MessageAttachment> images() {
        return attachments.stream().filter(MessageAttachment::isImage).toList();
    }

    public boolean isReplyMessage() {
        return messageType == 103 || (referenceMessageIndex != null && !referenceMessageIndex.isBlank());
    }

    public List<MessageElement> referencedElements() {
        return messageElements.stream().flatMap(element -> element.flatten().stream()).toList();
    }

    public String referencedText() {
        return referencedElements().stream()
                .map(MessageElement::content)
                .filter(Objects::nonNull)
                .map(String::strip)
                .filter(text -> !text.isEmpty())
                .distinct()
                .reduce((left, right) -> left + "\n" + right)
                .orElse("");
    }

    public List<MessageAttachment> referencedAttachments() {
        return referencedElements().stream()
                .flatMap(element -> element.attachments().stream())
                .distinct()
                .toList();
    }

    public List<MessageAttachment> allAttachments() {
        return Stream.concat(attachments.stream(), referencedAttachments().stream()).distinct().toList();
    }

    public List<MessageAttachment> referencedImages() {
        return referencedAttachments().stream().filter(MessageAttachment::isImage).toList();
    }

    public List<MessageAttachment> allImages() {
        return allAttachments().stream().filter(MessageAttachment::isImage).toList();
    }

    public static GroupMessageEvent fromJson(JsonNode data, boolean atMessage) {
        String id = required(data, "id");
        String groupOpenid = required(data, "group_openid");
        JsonNode author = data.path("author");
        String memberOpenid = required(author, "member_openid");
        String nickname = author.path("member_nickname").asText("");
        if (nickname.isBlank()) {
            nickname = author.path("username").asText("群友");
        }
        List<MessageAttachment> attachments = new ArrayList<>();
        for (JsonNode attachment : data.path("attachments")) {
            attachments.add(MessageAttachment.fromJson(attachment));
        }
        List<MessageElement> messageElements = new ArrayList<>();
        for (JsonNode element : data.path("msg_elements")) {
            messageElements.add(MessageElement.fromJson(element));
        }
        return new GroupMessageEvent(
                id,
                groupOpenid,
                memberOpenid,
                nickname,
                data.path("content").asText(""),
                atMessage,
                attachments,
                data.path("message_type").asInt(0),
                referenceMessageIndex(data.path("message_scene").path("ext")),
                messageElements,
                author.path("member_role").asText("member")
        );
    }

    private static String referenceMessageIndex(JsonNode extensions) {
        for (JsonNode extension : extensions) {
            String value = extension.asText("");
            if (value.startsWith("ref_msg_idx=")) {
                return value.substring("ref_msg_idx=".length());
            }
        }
        return "";
    }

    private static String required(JsonNode node, String field) {
        String value = node.path(field).asText("");
        if (value.isBlank()) {
            throw new IllegalArgumentException("群消息缺少字段 " + field);
        }
        return value;
    }
}
