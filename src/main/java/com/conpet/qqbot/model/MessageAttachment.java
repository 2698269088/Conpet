package com.conpet.qqbot.model;

import com.fasterxml.jackson.databind.JsonNode;

public record MessageAttachment(
        String url,
        String contentType,
        String filename,
        int width,
        int height,
        long size,
        String asrReferText
) {
    public MessageAttachment(
            String url,
            String contentType,
            String filename,
            int width,
            int height,
            long size
    ) {
        this(url, contentType, filename, width, height, size, "");
    }
    public static MessageAttachment fromJson(JsonNode data) {
        return new MessageAttachment(
                data.path("url").asText(""),
                data.path("content_type").asText(""),
                data.path("filename").asText("image"),
                data.path("width").asInt(0),
                data.path("height").asInt(0),
                data.path("size").asLong(0),
                data.path("asr_refer_text").asText("")
        );
    }

    public boolean isImage() {
        return contentType != null && contentType.toLowerCase().startsWith("image/");
    }

    public boolean isVoice() {
        return contentType != null && (contentType.equalsIgnoreCase("voice")
                || contentType.toLowerCase().startsWith("audio/"));
    }

    public boolean isVideo() {
        return contentType != null && contentType.toLowerCase().startsWith("video/");
    }
}
