package com.conpet.qqbot.storage;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GroupMessageRepositoryTest {
    @TempDir
    Path tempDir;
    private BotDatabase database;
    private GroupMessageRepository repository;

    @BeforeEach
    void setUp() {
        database = new BotDatabase(tempDir.resolve("history.db"));
        repository = new GroupMessageRepository(database);
    }

    @AfterEach
    void tearDown() {
        database.close();
    }

    @Test
    void messageTableIsCreatedOnlyOnActivationAndGroupsAreIndependent() {
        assertFalse(repository.messageTableExists());
        assertFalse(repository.isActivated("group-a"));

        repository.activate("group-a", "member-a", Instant.parse("2026-12-15T00:00:00Z"));

        assertTrue(repository.messageTableExists());
        assertTrue(repository.isActivated("group-a"));
        assertFalse(repository.isActivated("group-b"));
    }

    @Test
    void pruneKeepsOnlyLatestOneHundredMessagesPerGroup() {
        Instant start = Instant.parse("2026-12-15T00:00:00Z");
        repository.activate("group-a", "member-a", start);
        repository.activate("group-b", "member-b", start);
        for (int i = 0; i <= 100; i++) {
            repository.append(record("group-a-message-" + i, "内容" + i, start), "group-a");
        }
        for (int i = 0; i < 5; i++) {
            repository.append(record("group-b-message-" + i, "B群内容" + i, start), "group-b");
        }

        assertEquals(101, repository.count("group-a"));
        repository.prune("group-a");

        List<GroupMessageRecord> groupA = repository.recent("group-a");
        List<GroupMessageRecord> groupB = repository.recent("group-b");
        assertEquals(100, groupA.size());
        assertEquals("group-a-message-1", groupA.get(0).messageId());
        assertEquals("group-a-message-100", groupA.get(99).messageId());
        assertEquals(5, groupB.size());
    }

    private static GroupMessageRecord record(String id, String content, Instant time) {
        return new GroupMessageRecord(id, "member", "成员", content, time);
    }
}
