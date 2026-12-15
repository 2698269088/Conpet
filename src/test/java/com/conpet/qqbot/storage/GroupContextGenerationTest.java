package com.conpet.qqbot.storage;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class GroupContextGenerationTest {
    @TempDir
    Path tempDir;

    @Test
    void staleCompressionCannotOverwriteResetContext() {
        BotDatabase database = new BotDatabase(tempDir.resolve("generation.db"));
        GroupMessageRepository repository = new GroupMessageRepository(database);
        repository.activate("group", "member", Instant.now());
        repository.saveSummaryAndDelete("group", "旧摘要", 0, 0, Instant.now());

        long generation = repository.resetContext("group", Instant.now());
        boolean saved = repository.saveSummaryAndDelete("group", "过期摘要", 0, 0, Instant.now());

        assertEquals(1, generation);
        assertFalse(saved);
        assertEquals("", repository.summary("group"));
        database.close();
    }
}
