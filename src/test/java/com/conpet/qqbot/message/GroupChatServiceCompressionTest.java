package com.conpet.qqbot.message;

import com.conpet.qqbot.image.ChatModelClient;
import com.conpet.qqbot.image.DownloadedImage;
import com.conpet.qqbot.image.ImageRecognitionService;
import com.conpet.qqbot.model.GroupMessageEvent;
import com.conpet.qqbot.storage.BotDatabase;
import com.conpet.qqbot.storage.GroupMessageRecord;
import com.conpet.qqbot.storage.GroupMessageRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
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

class GroupChatServiceCompressionTest {
    @TempDir
    Path tempDir;
    private BotDatabase database;
    private GroupMessageRepository repository;
    private CompressionModel model;
    private GroupChatService service;

    @BeforeEach
    void setUp() {
        database = new BotDatabase(tempDir.resolve("compression.db"));
        repository = new GroupMessageRepository(database);
        model = new CompressionModel();
        service = new GroupChatService(
                repository, model, ImageRecognitionService.disabled("未配置"), new ObjectMapper()
        );
        repository.activate("group-a", "member", Instant.parse("2026-12-15T00:00:00Z"));
        repository.activate("group-b", "member", Instant.parse("2026-12-15T00:00:00Z"));
    }

    @AfterEach
    void tearDown() {
        service.close();
        database.close();
    }

    @Test
    void eachGroupCompressesIndependentlyAndAnswerUsesOwnSummary() {
        recordMessages("group-a", "A");
        recordMessages("group-b", "B");

        assertEquals(2, model.compressionCalls);
        assertEquals(51, repository.count("group-a"));
        assertEquals(51, repository.count("group-b"));
        assertEquals("A群压缩摘要", repository.summary("group-a"));
        assertEquals("B群压缩摘要", repository.summary("group-b"));

        String answer = service.answer(new GroupMessageEvent(
                "current", "group-a", "member", "成员", "继续回答", true
        ));

        assertEquals("AI回答", answer);
        assertTrue(model.lastAnswerPrompt.contains("A群压缩摘要"));
        assertFalse(model.lastAnswerPrompt.contains("B群压缩摘要"));
    }

    @Test
    void missingModelFallsBackToLatestOneHundredWithoutSummary() {
        GroupChatService withoutModel = new GroupChatService(
                repository, null, ImageRecognitionService.disabled("未配置"), new ObjectMapper()
        );
        java.util.concurrent.CompletableFuture<Void> last = null;
        for (int i = 0; i <= 100; i++) {
            last = withoutModel.record(record("fallback-" + i, "内容" + i), "group-a");
        }
        if (last != null) {
            last.join();
        }
        withoutModel.close();

        assertEquals(100, repository.count("group-a"));
        assertEquals("", repository.summary("group-a"));
    }

    @Test
    void bootstrapPromptPackagesSessionMessagesAndTruncatesLongHistory() {
        java.util.List<SessionBootstrapBuffer.BootstrapMessage> bootstrap = new java.util.ArrayList<>();
        for (int i = 1; i <= 30; i++) {
            bootstrap.add(new SessionBootstrapBuffer.BootstrapMessage(
                    "m-" + i, "member", "群友" + i,
                    i == 1 ? "长内容".repeat(400) : "打包消息-" + i,
                    Instant.parse("2026-12-15T00:00:00Z")
            ));
        }
        GroupMessageEvent current = new GroupMessageEvent(
                "current-at", "group-a", "member", "成员", "新会话提问", true
        );
        bootstrap.add(new SessionBootstrapBuffer.BootstrapMessage(
                "current-at", "member", "成员", "新会话提问", Instant.parse("2026-12-15T00:01:00Z")
        ));

        service.answer(current, bootstrap);

        assertTrue(model.lastAnswerPrompt.contains("session_bootstrap_messages"));
        assertTrue(model.lastAnswerPrompt.contains("打包消息-30"));
        assertTrue(model.lastAnswerPrompt.contains("新会话提问"));
        assertTrue(model.lastAnswerPrompt.contains("\"is_current\" : true"));
        assertTrue(model.lastAnswerPrompt.contains("…（已截断）"));
        assertFalse(model.lastAnswerPrompt.contains("recent_group_history"));
    }

    @Test
    void customBotNameIsUsedInSystemPromptAndAssistantHistory() {
        CompressionModel customModel = new CompressionModel();
        GroupChatService named = new GroupChatService(
                repository, customModel, ImageRecognitionService.disabled("未配置"), new ObjectMapper(),
                null, false, "小助手"
        );
        GroupMessageEvent event = new GroupMessageEvent(
                "current", "group-a", "member", "成员", "继续回答", true
        );
        long generation = repository.contextGeneration("group-a");

        named.answer(event);
        named.recordAssistant(event, "回答", generation);

        assertTrue(customModel.lastSystemPrompt.contains("你是 小助手（QQ 群机器人）"));
        List<GroupMessageRecord> history = repository.recent("group-a");
        assertEquals("小助手", history.get(history.size() - 1).nickname());
        assertEquals("assistant", history.get(history.size() - 1).role());
        named.close();
    }

    private void recordMessages(String group, String prefix) {
        java.util.concurrent.CompletableFuture<Void> last = null;
        for (int i = 0; i <= 100; i++) {
            last = service.record(record(group + "-" + i, prefix + "内容" + i), group);
        }
        if (last != null) {
            last.join();
        }
    }

    private static GroupMessageRecord record(String id, String content) {
        return new GroupMessageRecord(
                id, "member", "成员", content, Instant.parse("2026-12-15T00:00:00Z")
        );
    }

    private static final class CompressionModel implements ChatModelClient {
        private int compressionCalls;
        private String lastAnswerPrompt;
        private String lastSystemPrompt;

        @Override
        public boolean supportsVision() {
            return false;
        }

        @Override
        public String chatWithImages(String prompt, List<DownloadedImage> images) {
            throw new AssertionError("压缩测试不应调用图片接口");
        }

        @Override
        public String chatWithText(String prompt) {
            return "AI回答";
        }

        @Override
        public String chatWithSystem(String systemPrompt, String userPrompt) {
            lastSystemPrompt = systemPrompt;
            if (systemPrompt.contains("压缩器")) {
                compressionCalls++;
                return userPrompt.contains("A内容0") ? "A群压缩摘要" : "B群压缩摘要";
            }
            lastAnswerPrompt = userPrompt;
            return "AI回答";
        }
    }
}
