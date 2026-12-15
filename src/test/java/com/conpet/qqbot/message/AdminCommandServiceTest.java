package com.conpet.qqbot.message;

import com.conpet.qqbot.image.ImageRecognitionService;
import com.conpet.qqbot.resilience.CircuitBreaker;
import com.conpet.qqbot.resilience.ResilientExecutor;
import com.conpet.qqbot.storage.BotDatabase;
import com.conpet.qqbot.storage.GroupMessageRecord;
import com.conpet.qqbot.storage.GroupMessageRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AdminCommandServiceTest {
    @TempDir
    Path tempDir;

    @Test
    void stopResumeResetAndStatusManageOnlyGroupContext() {
        BotDatabase database = new BotDatabase(tempDir.resolve("admin.db"));
        GroupMessageRepository repository = new GroupMessageRepository(database);
        repository.activate("group", "member", Instant.parse("2026-12-15T00:00:00Z"));
        GroupChatService chat = new GroupChatService(
                repository, null, ImageRecognitionService.disabled("未配置"), new ObjectMapper()
        );
        AdminCommandService admin = new AdminCommandService(
                repository, chat, () -> new PipelineStats(1, 2, 3), () -> true,
                new ResilientExecutor(0, new CircuitBreaker(3, 60, Clock.systemUTC()))
        );
        repository.append(new GroupMessageRecord(
                "id", "member", "成员", "历史", Instant.now()
        ), "group");

        admin.stop("group");
        assertFalse(repository.isRecordingEnabled("group"));
        admin.resume("group");
        assertTrue(repository.isRecordingEnabled("group"));
        assertTrue(admin.status("group").contains("原始消息：1"));
        admin.reset("group");

        assertEquals(0, repository.count("group"));
        assertEquals(1, repository.contextGeneration("group"));
        chat.close();
        database.close();
    }

    @Test
    void resetReopensSessionBootstrapBuffer() {
        BotDatabase database = new BotDatabase(tempDir.resolve("session-reset.db"));
        GroupMessageRepository repository = new GroupMessageRepository(database);
        GroupChatService chat = new GroupChatService(
                repository, null, ImageRecognitionService.disabled("未配置"), new ObjectMapper()
        );
        SessionBootstrapBuffer buffer = new SessionBootstrapBuffer(Clock.systemUTC(), repository::isActivated);
        AdminCommandService admin = new AdminCommandService(
                repository, chat, () -> new PipelineStats(0, 0, 0), () -> true,
                new ResilientExecutor(0, new CircuitBreaker(3, 60, Clock.systemUTC())), false, buffer
        );
        com.conpet.qqbot.model.GroupMessageEvent event = new com.conpet.qqbot.model.GroupMessageEvent(
                "at", "group", "member", "成员", "你好", true
        );
        buffer.initialize("group");
        buffer.consume(event, "你好");
        assertFalse(buffer.isPending("group"));

        String response = admin.reset("group");

        assertTrue(buffer.isPending("group"));
        assertTrue(response.contains("新会话已启动"));
        chat.close();
        database.close();
    }

    @Test
    void thinkingCanBeOverriddenPerGroupAndRestoredToDefault() {
        BotDatabase database = new BotDatabase(tempDir.resolve("thinking.db"));
        GroupMessageRepository repository = new GroupMessageRepository(database);
        GroupChatService chat = new GroupChatService(
                repository, null, ImageRecognitionService.disabled("未配置"), new ObjectMapper(),
                null, false
        );
        AdminCommandService admin = new AdminCommandService(
                repository, chat, () -> new PipelineStats(0, 0, 0), () -> true,
                new ResilientExecutor(0, new CircuitBreaker(3, 60, Clock.systemUTC())), false
        );

        assertFalse(chat.thinkingEnabled("group-a"));
        assertTrue(admin.thinking("group-a", "on").contains("已开启"));
        assertTrue(chat.thinkingEnabled("group-a"));
        assertFalse(chat.thinkingEnabled("group-b"));
        assertTrue(admin.thinking("group-a", "off").contains("已关闭"));
        assertFalse(chat.thinkingEnabled("group-a"));
        repository.setThinkingOverride("group-a", true);
        String restored = admin.thinking("group-a", "default");
        assertTrue(restored.contains("恢复") && restored.contains("关闭"));
        assertFalse(chat.thinkingEnabled("group-a"));
        assertTrue(admin.thinking("group-a", "invalid").contains("参数无效"));
        admin.stop("group-a");
        assertTrue(admin.status("group-a").contains("深度思考：关闭"));
        chat.close();
        database.close();
    }
}
