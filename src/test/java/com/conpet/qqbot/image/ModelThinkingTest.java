package com.conpet.qqbot.image;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ModelThinkingTest {
    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void deepSeekUsesThinkingObjectAndReasoningEffort() {
        ObjectNode disabled = mapper.createObjectNode();
        ModelThinking.apply(disabled, false, "auto", "deepseek-flash", "https://api.deepseek.com");
        assertEquals("disabled", disabled.path("thinking").path("type").asText());
        assertEquals("none", disabled.path("reasoning_effort").asText());

        ObjectNode enabled = mapper.createObjectNode();
        ModelThinking.apply(enabled, true, "auto", "deepseek-flash", "https://api.deepseek.com");
        assertEquals("enabled", enabled.path("thinking").path("type").asText());
        assertFalse(enabled.has("reasoning_effort"));
    }

    @Test
    void openAiCompatibleUsesReasoningEffortOnlyWhenDisabled() {
        ObjectNode disabled = mapper.createObjectNode();
        ModelThinking.apply(disabled, false, "auto", "gpt-compatible", "https://model.example");
        assertFalse(disabled.has("thinking"));
        assertEquals("none", disabled.path("reasoning_effort").asText());

        ObjectNode enabled = mapper.createObjectNode();
        ModelThinking.apply(enabled, true, "auto", "gpt-compatible", "https://model.example");
        assertFalse(enabled.has("thinking"));
        assertFalse(enabled.has("reasoning_effort"));
    }

    @Test
    void explicitFormatOverridesAutomaticDetection() {
        ObjectNode payload = mapper.createObjectNode();
        ModelThinking.apply(payload, false, "openai", "deepseek-flash", "https://api.deepseek.com");
        assertFalse(payload.has("thinking"));
        assertEquals("none", payload.path("reasoning_effort").asText());

        ObjectNode explicitDeepSeek = mapper.createObjectNode();
        ModelThinking.apply(explicitDeepSeek, true, "deepseek", "custom-model", "https://gateway.example");
        assertTrue(explicitDeepSeek.path("thinking").path("type").asText().equals("enabled"));
    }
}
