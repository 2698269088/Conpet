package com.conpet.qqbot.message;

import com.conpet.qqbot.image.ImageRecognitionService;
import com.conpet.qqbot.model.GroupMessageEvent;
import com.conpet.qqbot.model.MessageAttachment;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MessageContentServiceTest {
    @Test
    void storesOnlyTextRepresentationsForMedia() {
        ImageRecognitionService images = (prompt, attachments) -> "一张写着测试的图片";
        MessageContentService service = new MessageContentService(images);
        List<MessageAttachment> attachments = List.of(
                new MessageAttachment("https://secret/image", "image/jpeg", "a.jpg", 0, 0, 10),
                new MessageAttachment("https://secret/voice", "voice", "a.silk", 0, 0, 10, "语音内容"),
                new MessageAttachment("https://secret/video", "video/mp4", "a.mp4", 0, 0, 10),
                new MessageAttachment("https://secret/file", "file", "a.zip", 0, 0, 10)
        );
        GroupMessageEvent event = new GroupMessageEvent(
                "id", "group", "member", "成员", "看这些", false, attachments
        );

        String stored = service.toStoredText(event);

        assertTrue(stored.contains("看这些"));
        assertTrue(stored.contains("[图片转文字] 一张写着测试的图片"));
        assertTrue(stored.contains("[语音转文字] 语音内容"));
        assertTrue(stored.contains("[视频]"));
        assertTrue(stored.contains("[附件]"));
        assertFalse(stored.contains("https://"));

        String buffered = service.toBufferedText(event);
        assertTrue(buffered.contains("[图片]"));
        assertTrue(buffered.contains("[语音转文字] 语音内容"));
        assertFalse(buffered.contains("图片转文字"));
    }

    @Test
    void unavailableImageServiceAndMissingAsrUsePlaceholders() {
        MessageContentService service = new MessageContentService(
                ImageRecognitionService.disabled("未配置")
        );
        List<MessageAttachment> attachments = List.of(
                new MessageAttachment("url", "image/png", "a.png", 0, 0, 10),
                new MessageAttachment("url", "voice", "a.silk", 0, 0, 10, "")
        );

        String stored = service.toStoredText(new GroupMessageEvent(
                "id", "group", "member", "成员", "", false, attachments
        ));

        assertTrue(stored.contains("[图片（无法转换为文字）]"));
        assertTrue(stored.contains("[语音（无可用转写）]"));
    }
}
