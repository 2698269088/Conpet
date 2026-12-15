package com.conpet.qqbot.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BotConfigYamlTest {
    @TempDir
    Path tempDir;

    @Test
    void loadsCompleteYamlConfiguration() throws Exception {
        Path configFile = write("application.yml", """
                bot:
                  name: "小助手"
                qq:
                  app-id: "yaml-app"
                  app-secret: "yaml-secret"
                  api-base-url: "https://qq.example/"
                database:
                  path: "./yaml.db"
                search:
                  bocha:
                    api-key: "yaml-bocha"
                    base-url: "https://bocha.example/"
                  deepseek:
                    api-key: "yaml-deepseek"
                    base-url: "https://deepseek.example/"
                """);

        BotConfig config = BotConfig.load(configFile, Map.of());

        assertEquals("小助手", config.botName());
        assertEquals("yaml-app", config.appId());
        assertEquals("yaml-secret", config.appSecret());
        assertEquals("https://qq.example", config.apiBaseUrl());
        assertEquals(Path.of("./yaml.db").toAbsolutePath().normalize(), config.databasePath());
        assertEquals("yaml-bocha", config.bochaApiKey().orElseThrow());
        assertEquals("https://bocha.example", config.bochaBaseUrl());
        assertEquals("yaml-deepseek", config.deepSeekApiKey().orElseThrow());
        assertEquals("https://deepseek.example", config.deepSeekBaseUrl());
    }

    @Test
    void optionalSectionsUseDefaults() throws Exception {
        Path configFile = write("minimal.yml", """
                qq:
                  app-id: "yaml-app"
                  app-secret: "yaml-secret"
                """);

        BotConfig config = BotConfig.load(configFile, Map.of());

        assertEquals(BotConfig.DEFAULT_BOT_NAME, config.botName());
        assertEquals("https://api.bot.qq.com", config.apiBaseUrl());
        assertTrue(config.bochaApiKey().isEmpty());
        assertTrue(config.deepSeekApiKey().isEmpty());
        assertEquals(BotConfig.DEFAULT_BOCHA_BASE_URL, config.bochaBaseUrl());
        assertEquals(BotConfig.DEFAULT_DEEPSEEK_BASE_URL, config.deepSeekBaseUrl());
    }

    @Test
    void environmentVariablesOverrideYamlValues() throws Exception {
        Path configFile = write("override.yml", """
                qq:
                  app-id: "yaml-app"
                  app-secret: "yaml-secret"
                search:
                  bocha:
                    api-key: "yaml-bocha"
                """);
        Map<String, String> environment = Map.of(
                "BOT_NAME", "环境变量助手",
                "QQ_APP_ID", "environment-app",
                "BOCHA_API_KEY", "environment-bocha"
        );

        BotConfig config = BotConfig.load(configFile, environment);

        assertEquals("环境变量助手", config.botName());
        assertEquals("environment-app", config.appId());
        assertEquals("yaml-secret", config.appSecret());
        assertEquals("environment-bocha", config.bochaApiKey().orElseThrow());
    }

    @Test
    void missingRequiredValueAndMissingFileHaveActionableErrors() throws Exception {
        Path configFile = write("invalid.yml", """
                qq:
                  app-id: "yaml-app"
                """);

        IllegalStateException missingValue = assertThrows(
                IllegalStateException.class,
                () -> BotConfig.load(configFile, Map.of())
        );
        assertTrue(missingValue.getMessage().contains("qq.app-secret"));

        IllegalStateException missingFile = assertThrows(
                IllegalStateException.class,
                () -> BotConfig.load(tempDir.resolve("missing.yml"), Map.of())
        );
        assertTrue(missingFile.getMessage().contains("application.example.yml"));
    }

    @Test
    void invalidBotNameIsRejected() throws Exception {
        Path configFile = write("invalid-name.yml", """
                bot:
                  name: "第一行\\n第二行"
                qq:
                  app-id: "yaml-app"
                  app-secret: "yaml-secret"
                """);

        IllegalArgumentException error = assertThrows(
                IllegalArgumentException.class,
                () -> BotConfig.load(configFile, Map.of())
        );
        assertTrue(error.getMessage().contains("bot.name"));
    }

    private Path write(String name, String content) throws Exception {
        Path path = tempDir.resolve(name);
        Files.writeString(path, content);
        return path;
    }
}
