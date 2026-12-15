package com.conpet.qqbot.config;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BotConfigSearchTest {
    @Test
    void searchKeysAreOptionalForExistingBotStartup() {
        BotConfig config = new BotConfig("app", "secret", Path.of("bot.db"), "https://api.bot.qq.com");

        assertTrue(config.bochaApiKey().isEmpty());
        assertTrue(config.deepSeekApiKey().isEmpty());
        assertEquals(BotConfig.DEFAULT_BOCHA_BASE_URL, config.bochaBaseUrl());
        assertEquals(BotConfig.DEFAULT_DEEPSEEK_BASE_URL, config.deepSeekBaseUrl());
    }

    @Test
    void configuredSearchClientsReadTheirOwnKeysAndBaseUrls() {
        BotConfig config = new BotConfig(
                "app", "secret", Path.of("bot.db"), "https://api.bot.qq.com",
                "bocha-key", "https://search.bocha.example/",
                "deepseek-key", "https://search.deepseek.example/"
        );

        assertEquals("bocha-key", config.bochaApiKey().orElseThrow());
        assertEquals("https://search.bocha.example", config.bochaBaseUrl());
        assertEquals("deepseek-key", config.deepSeekApiKey().orElseThrow());
        assertEquals("https://search.deepseek.example", config.deepSeekBaseUrl());
    }
}
