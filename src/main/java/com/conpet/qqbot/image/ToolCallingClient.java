package com.conpet.qqbot.image;

import com.fasterxml.jackson.databind.node.ArrayNode;

public interface ToolCallingClient {
    ToolModelResponse complete(ArrayNode messages, boolean toolsEnabled);

    default ToolModelResponse complete(ArrayNode messages, boolean toolsEnabled, boolean thinkingEnabled) {
        return complete(messages, toolsEnabled);
    }
}
