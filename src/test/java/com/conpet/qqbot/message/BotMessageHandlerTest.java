package com.conpet.qqbot.message;

import com.conpet.qqbot.command.CheckInService;
import com.conpet.qqbot.command.CommandDispatcher;
import com.conpet.qqbot.command.LuckService;
import com.conpet.qqbot.image.ChatModelClient;
import com.conpet.qqbot.image.DownloadedImage;
import com.conpet.qqbot.image.ImageRecognitionService;
import com.conpet.qqbot.model.GroupMessageEvent;
import com.conpet.qqbot.storage.BotDatabase;
import com.conpet.qqbot.storage.CheckInRepository;
import com.conpet.qqbot.storage.GroupMessageRepository;
import com.conpet.qqbot.storage.ProcessedMessageRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BotMessageHandlerTest {
    private static final Instant START = Instant.parse("2026-12-15T00:00:00Z");

    @TempDir
    Path tempDir;
    private BotDatabase database;
    private ProcessedMessageRepository processedMessages;
    private GroupMessageRepository groupMessages;
    private CommandDispatcher dispatcher;
    private ImageRecognitionService imageRecognitionService;
    private final Clock clock = Clock.fixed(START, ZoneOffset.UTC);

    @BeforeEach
    void setUp() {
        database = new BotDatabase(tempDir.resolve("messages.db"));
        processedMessages = new ProcessedMessageRepository(database);
        groupMessages = new GroupMessageRepository(database);
        Clock businessClock = Clock.fixed(START, CheckInService.BUSINESS_ZONE);
        dispatcher = new CommandDispatcher(
                new CheckInService(new CheckInRepository(database), businessClock),
                new LuckService(businessClock)
        );
        imageRecognitionService = (prompt, attachments) -> "图片描述";
    }

    @AfterEach
    void tearDown() {
        database.close();
    }

    @Test
    void plainMessagesBeforeFirstMentionDoNotCreateMessageTable() {
        FakeModel model = new FakeModel();
        List<String> replies = new ArrayList<>();
        BotMessageHandler handler = handler(model, (event, body) -> replies.add(body));

        handler.handle(event("plain-1", "group-a", false, "未激活消息"));

        assertFalse(groupMessages.messageTableExists());
        assertFalse(groupMessages.isActivated("group-a"));
        assertTrue(replies.isEmpty());
        assertEquals(0, model.calls);
    }

    @Test
    void preActivationMessagesAreBufferedInMemoryAndPackagedWithFirstMention() {
        FakeModel model = new FakeModel();
        List<String> replies = new ArrayList<>();
        BotMessageHandler handler = handler(model, (event, body) -> replies.add(body));

        for (int i = 1; i <= 35; i++) {
            handler.handle(event("plain-" + i, "group-a", false,
                    String.format("[MSG-%02d] 普通消息", i)));
        }

        assertFalse(groupMessages.messageTableExists());
        assertTrue(replies.isEmpty());
        assertEquals(0, model.calls);

        handler.handle(event("at-first", "group-a", true, "首次提问"));

        assertEquals(1, model.calls);
        assertTrue(model.lastUserPrompt.contains("session_bootstrap_messages"));
        assertTrue(model.lastUserPrompt.contains("new_session"));
        assertTrue(model.lastUserPrompt.contains("[MSG-06]"));
        assertTrue(model.lastUserPrompt.contains("[MSG-35]"));
        assertTrue(model.lastUserPrompt.contains("首次提问"));
        assertFalse(model.lastUserPrompt.contains("[MSG-01]"));
        assertEquals("AI回答", replies.get(0));
    }

    @Test
    void resetStartsFreshSessionBufferAndNextMentionPackagesOnlyNewMessages() {
        FakeModel model = new FakeModel();
        SessionBootstrapBuffer buffer = new SessionBootstrapBuffer(clock, groupMessages::isActivated);
        List<String> replies = new ArrayList<>();
        GroupChatService groupChat = new GroupChatService(
                groupMessages, model, imageRecognitionService, new ObjectMapper()
        );
        BotMessageHandler handler = new BotMessageHandler(
                dispatcher, processedMessages, groupMessages, new MessageContentService(imageRecognitionService),
                groupChat, (event, body) -> replies.add(body), clock,
                new com.conpet.qqbot.resilience.TokenBucketRateLimiter(),
                com.conpet.qqbot.config.RuntimeConfig.defaults(), buffer
        );

        handler.handle(event("old-at", "group-a", true, "旧会话问题"));
        groupChat.reset("group-a");
        buffer.reset("group-a");
        handler.handle(event("new-plain-1", "group-a", false, "重置后消息一"));
        handler.handle(event("new-plain-2", "group-a", false, "重置后消息二"));
        handler.handle(event("new-at", "group-a", true, "新会话问题"));

        assertEquals(2, model.calls);
        assertTrue(model.lastUserPrompt.contains("session_bootstrap_messages"));
        assertTrue(model.lastUserPrompt.contains("重置后消息一"));
        assertTrue(model.lastUserPrompt.contains("重置后消息二"));
        assertTrue(model.lastUserPrompt.contains("新会话问题"));
        assertFalse(model.lastUserPrompt.contains("旧会话问题"));
    }

    @Test
    void firstMentionActivatesHistoryAndOnlyLaterMentionsCallModel() {
        FakeModel model = new FakeModel();
        List<String> replies = new ArrayList<>();
        BotMessageHandler handler = handler(model, (event, body) -> replies.add(body));

        handler.handle(event("at-1", "group-a", true, "你好"));
        handler.handle(event("plain-2", "group-a", false, "这是一条群历史"));
        handler.handle(event("at-3", "group-a", true, "根据上文回答"));
        handler.handle(event("plain-other", "group-b", false, "其他群不能激活"));

        assertTrue(groupMessages.isActivated("group-a"));
        assertFalse(groupMessages.isActivated("group-b"));
        assertEquals(5, groupMessages.recent("group-a").size());
        assertEquals(2, replies.size());
        assertEquals(2, model.calls);
        assertTrue(model.lastUserPrompt.contains("这是一条群历史"));
    }

    @Test
    void slashMessagesNeverCallModelAndAtSlashAlsoActivatesGroup() {
        FakeModel model = new FakeModel();
        List<String> replies = new ArrayList<>();
        BotMessageHandler handler = handler(model, (event, body) -> replies.add(body));

        handler.handle(event("command-1", "group-a", true, "/签到"));
        handler.handle(event("plain-2", "group-a", false, "签到"));
        handler.handle(event("command-3", "group-a", true, "/今日人品"));

        assertTrue(groupMessages.isActivated("group-a"));
        assertEquals(3, groupMessages.recent("group-a").size());
        assertEquals(2, replies.size());
        assertTrue(replies.get(0).contains("签到成功"));
        assertEquals(0, model.calls);
    }

    @Test
    void duplicateMentionOnlyRepliesAndRecordsOnce() {
        FakeModel model = new FakeModel();
        List<String> replies = new ArrayList<>();
        BotMessageHandler handler = handler(model, (event, body) -> replies.add(body));
        GroupMessageEvent event = event("duplicate", "group-a", true, "你好");

        handler.handle(event);
        handler.handle(event);

        assertEquals(1, replies.size());
        assertEquals(1, model.calls);
        assertEquals(2, groupMessages.recent("group-a").size());
    }

    @Test
    void failedReplyIsNotMarkedAsProcessed() {
        BotMessageHandler handler = handler(new FakeModel(), (event, body) -> {
            throw new IllegalStateException("模拟发送失败");
        });
        GroupMessageEvent event = event("failed", "group-a", true, "你好");

        assertThrows(IllegalStateException.class, () -> handler.handle(event));
        assertFalse(processedMessages.isProcessed("failed"));
    }

    private BotMessageHandler handler(FakeModel model, GroupMessageSender sender) {
        GroupChatService groupChat = new GroupChatService(
                groupMessages, model, imageRecognitionService, new ObjectMapper()
        );
        return new BotMessageHandler(
                dispatcher,
                processedMessages,
                groupMessages,
                new MessageContentService(imageRecognitionService),
                groupChat,
                sender,
                clock
        );
    }

    private static GroupMessageEvent event(String id, String group, boolean atMessage, String content) {
        return new GroupMessageEvent(id, group, "member-a", "测试成员", content, atMessage);
    }

    private static final class FakeModel implements ChatModelClient {
        private int calls;
        private String lastUserPrompt;

        @Override
        public boolean supportsVision() {
            return false;
        }

        @Override
        public String chatWithImages(String prompt, List<DownloadedImage> images) {
            throw new AssertionError("纯文本测试不应调用图片接口");
        }

        @Override
        public String chatWithText(String prompt) {
            calls++;
            lastUserPrompt = prompt;
            return "AI回答";
        }

        @Override
        public String chatWithSystem(String systemPrompt, String userPrompt) {
            calls++;
            lastUserPrompt = userPrompt;
            return "AI回答";
        }
    }
}
