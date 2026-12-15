package com.conpet.qqbot.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RuntimeConfigYamlTest {
    @TempDir
    Path tempDir;

    @Test
    void loadsRuntimeSearchAndAdministratorSettings() throws Exception {
        Path file = tempDir.resolve("runtime.yml");
        Files.writeString(file, """
                qq:
                  app-id: app
                  app-secret: secret
                search:
                  default-provider: deepseek
                  fallback-enabled: false
                  result-count: 8
                security:
                  bot-admins: [admin-a, admin-b]
                runtime:
                  queue-capacity: 88
                  ai-threads: 3
                  model-timeout-seconds: 45
                  ai-member-per-minute: 7
                """);

        BotConfig config = BotConfig.load(file, Map.of());

        assertEquals(88, config.runtime().queueCapacity());
        assertEquals(3, config.runtime().aiThreads());
        assertEquals(45, config.runtime().modelTimeoutSeconds());
        assertEquals(7, config.runtime().aiMemberPerMinute());
        assertEquals("deepseek", config.search().defaultProvider());
        assertEquals(8, config.search().resultCount());
        assertTrue(config.security().botAdmins().containsAll(java.util.Set.of("admin-a", "admin-b")));
    }
}
