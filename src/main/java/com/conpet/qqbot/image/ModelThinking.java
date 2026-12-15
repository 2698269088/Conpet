package com.conpet.qqbot.image;

import com.fasterxml.jackson.databind.node.ObjectNode;

import java.util.Locale;

public final class ModelThinking {
    private ModelThinking() {
    }

    public static void apply(
            ObjectNode payload,
            boolean enabled,
            String format,
            String model,
            String baseUrl
    ) {
        boolean deepSeek = "deepseek".equals(format)
                || "auto".equals(format) && (model.toLowerCase(Locale.ROOT).contains("deepseek")
                || baseUrl.toLowerCase(Locale.ROOT).contains("deepseek"));
        if (deepSeek) {
            payload.putObject("thinking").put("type", enabled ? "enabled" : "disabled");
            if (enabled) {
                payload.remove("reasoning_effort");
            } else {
                payload.put("reasoning_effort", "none");
            }
        } else {
            payload.remove("thinking");
            if (enabled) {
                payload.remove("reasoning_effort");
            } else {
                payload.put("reasoning_effort", "none");
            }
        }
    }
}
