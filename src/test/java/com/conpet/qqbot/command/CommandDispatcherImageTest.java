package com.conpet.qqbot.command;

import com.conpet.qqbot.image.ImageRecognitionService;
import com.conpet.qqbot.model.GroupMessageEvent;
import com.conpet.qqbot.model.MessageAttachment;
import com.conpet.qqbot.model.MessageElement;
import com.conpet.qqbot.storage.BotDatabase;
import com.conpet.qqbot.storage.CheckInRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CommandDispatcherImageTest {
    @TempDir
    Path tempDir;
    private BotDatabase database;
    private AtomicReference<String> prompt;
    private AtomicInteger calls;
    private AtomicInteger imageCount;
    private CommandDispatcher dispatcher;

    @BeforeEach
    void setUp() {
        database = new BotDatabase(tempDir.resolve("image-dispatcher.db"));
        Clock clock = Clock.fixed(Instant.parse("2026-12-14T16:00:00Z"), CheckInService.BUSINESS_ZONE);
        prompt = new AtomicReference<>();
        calls = new AtomicInteger();
        imageCount = new AtomicInteger();
        ImageRecognitionService images = (question, attachments) -> {
            calls.incrementAndGet();
            imageCount.set(attachments.size());
            prompt.set(question);
            return "识别结果";
        };
        dispatcher = new CommandDispatcher(
                new CheckInService(new CheckInRepository(database), clock),
                new LuckService(clock),
                images
        );
    }

    @AfterEach
    void tearDown() {
        database.close();
    }

    @Test
    void onlySlashImageCommandsTriggerRecognition() {
        assertEquals(Optional.of("识别结果"), dispatcher.dispatch(event("/识图 总结一下", false, true)));
        assertEquals("总结一下", prompt.get());
        assertEquals(Optional.of("识别结果"), dispatcher.dispatch(event("/识图", true, true)));
        assertEquals(2, calls.get());

        assertEquals(Optional.empty(), dispatcher.dispatch(event("这是什么？", true, true)));
        assertEquals(2, calls.get());
    }

    @Test
    void imageCommandWithoutAttachmentReturnsUsageAndUnmentionedImageIsSilent() {
        String usage = dispatcher.dispatch(event("/识图", false, false)).orElseThrow();
        assertTrue(usage.contains("附上图片"));
        assertEquals(0, calls.get());
        assertEquals(Optional.empty(), dispatcher.dispatch(event("普通图片", false, true)));
    }

    @Test
    void slashReplyUsesReferencedImageAndOriginalText() {
        MessageAttachment originalImage = new MessageAttachment(
                "https://example.com/replied.jpg", "image/jpeg", "replied.jpg", 10, 10, 100
        );
        MessageElement original = new MessageElement(
                "reference-1", 0, "这是原消息的文字", "other-member", "原发送者",
                List.of(originalImage), List.of()
        );
        GroupMessageEvent reply = new GroupMessageEvent(
                "reply-message", "group-a", "member-a", "成员", "/识图 分析一下", true,
                List.of(), 103, "reference-1", List.of(original)
        );

        assertEquals(Optional.of("识别结果"), dispatcher.dispatch(reply));
        assertEquals(1, imageCount.get());
        assertTrue(prompt.get().contains("分析一下"));
        assertTrue(prompt.get().contains("这是原消息的文字"));
    }

    private static GroupMessageEvent event(String content, boolean atMessage, boolean withImage) {
        List<MessageAttachment> attachments = withImage ? List.of(new MessageAttachment(
                "https://example.com/image.jpg", "image/jpeg", "image.jpg", 10, 10, 100
        )) : List.of();
        return new GroupMessageEvent(
                "message-id", "group-a", "member-a", "成员", content, atMessage, attachments
        );
    }
}
