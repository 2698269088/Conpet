package com.conpet.qqbot.image;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.List;

public record ToolModelResponse(
        String content,
        List<ToolCall> toolCalls,
        JsonNode assistantMessage
) {
    public ToolModelResponse {
        toolCalls = List.copyOf(toolCalls);
    }
}
