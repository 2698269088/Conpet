package com.conpet.qqbot.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BotConfigBundledTemplateTest {
    @TempDir
    Path tempDir;

    @Test
    void bundledTemplateGeneratesRootLevelRuntimeConfiguration() throws Exception {
        Path target = tempDir.resolve("application.yml");

        BotConfig.copyBundledTemplate(target);

        assertTrue(Files.isRegularFile(target));
        String yaml = Files.readString(target);
        assertTrue(yaml.contains("path: \"./conpet.db\""));
        assertTrue(yaml.contains("tessdata-path: \".\""));
        assertTrue(yaml.contains("name: \"Conpet\""));

        BotConfig config = BotConfig.load(target, Map.of());
        assertEquals(BotConfig.DEFAULT_BOT_NAME, config.botName());
        assertEquals(Path.of("./conpet.db").toAbsolutePath().normalize(), config.databasePath());
        assertEquals(".", config.image().localTessdataPath());
    }

    @Test
    void existingConfigurationIsNotOverwritten() throws Exception {
        Path target = tempDir.resolve("application.yml");
        Files.writeString(target, "existing-content");

        BotConfig.copyBundledTemplate(target);

        assertEquals("existing-content", Files.readString(target));
    }
}
