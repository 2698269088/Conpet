package com.conpet.qqbot.message;

import com.conpet.qqbot.image.ImageRecognitionService;
import com.conpet.qqbot.model.GroupMessageEvent;
import com.conpet.qqbot.model.MessageAttachment;

import java.util.List;

public final class MessageContentService {
    private static final int MAX_STORED_CHARACTERS = 6000;

    private final ImageRecognitionService imageRecognitionService;

    public MessageContentService(ImageRecognitionService imageRecognitionService) {
        this.imageRecognitionService = imageRecognitionService;
    }

    public String toStoredText(GroupMessageEvent event) {
        return formatText(event, true);
    }

    public String toBufferedText(GroupMessageEvent event) {
        return formatText(event, false);
    }

    private String formatText(GroupMessageEvent event, boolean recognizeImages) {
        StringBuilder text = new StringBuilder();
        append(text, event.content() == null ? "" : event.content().strip());
        if (!event.referencedText().isBlank()) {
            append(text, "[引用文字] " + event.referencedText());
        }
        for (MessageAttachment attachment : event.allAttachments()) {
            if (attachment.isImage()) {
                append(text, recognizeImages ? imageText(attachment) : "[图片]");
            } else if (attachment.isVoice()) {
                String transcript = attachment.asrReferText() == null ? "" : attachment.asrReferText().strip();
                append(text, transcript.isBlank() ? "[语音（无可用转写）]" : "[语音转文字] " + transcript);
            } else if (attachment.isVideo()) {
                append(text, "[视频]");
            } else {
                append(text, "[附件]");
            }
        }
        if (text.isEmpty()) {
            text.append("[无文字内容]");
        }
        if (text.length() > MAX_STORED_CHARACTERS) {
            return text.substring(0, MAX_STORED_CHARACTERS) + "\n[内容过长，已截断]";
        }
        return text.toString();
    }

    private String imageText(MessageAttachment attachment) {
        if (!imageRecognitionService.available()) {
            return "[图片（无法转换为文字）]";
        }
        try {
            String result = imageRecognitionService.recognize(
                    "请简要描述这张图片并提取其中文字，用于群聊历史记录。",
                    List.of(attachment)
            );
            return result.isBlank() ? "[图片（未识别到内容）]" : "[图片转文字] " + result;
        } catch (RuntimeException e) {
            return "[图片（文字转换失败）]";
        }
    }

    private static void append(StringBuilder target, String value) {
        if (value == null || value.isBlank()) {
            return;
        }
        if (!target.isEmpty()) {
            target.append('\n');
        }
        target.append(value);
    }
}
