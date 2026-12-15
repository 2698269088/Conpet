package com.conpet.qqbot.image;

import com.conpet.qqbot.model.MessageAttachment;

import java.util.List;
import java.util.regex.Pattern;

public final class DefaultImageRecognitionService implements ImageRecognitionService {
    public static final String DEFAULT_PROMPT = "请描述这些图片的内容，并提取其中有用的文字。";
    private static final String DEFAULT_OCR_PROMPT = "请整理并概括这些图片中的文字。";
    private static final int MAX_OCR_CHARACTERS_PER_IMAGE = 12_000;
    private static final Pattern BOX_MARKUP = Pattern.compile("<｜box｜>.*?<｜/box｜>", Pattern.DOTALL);
    private static final Pattern REF_MARKUP = Pattern.compile("<｜/?ref｜>");

    private final ImageDownloader downloader;
    private final ChatModelClient modelClient;
    private final OcrClient ocrClient;
    private final int maximumImages;

    public DefaultImageRecognitionService(
            ImageDownloader downloader,
            ChatModelClient modelClient,
            OcrClient ocrClient,
            int maximumImages
    ) {
        this.downloader = downloader;
        this.modelClient = modelClient;
        this.ocrClient = ocrClient;
        this.maximumImages = maximumImages;
    }

    @Override
    public String recognize(String prompt, List<MessageAttachment> attachments) {
        return recognizeInternal(prompt, attachments, null);
    }

    @Override
    public String recognize(String prompt, List<MessageAttachment> attachments, boolean thinkingEnabled) {
        return recognizeInternal(prompt, attachments, thinkingEnabled);
    }

    private String recognizeInternal(String prompt, List<MessageAttachment> attachments, Boolean thinkingEnabled) {
        List<DownloadedImage> images = downloader.download(attachments, maximumImages);
        if (images.isEmpty()) {
            throw new ImageRecognitionException("没有找到可识别的图片");
        }
        boolean defaultPrompt = prompt == null || prompt.isBlank() || "/识图".equals(prompt.strip());
        String question = defaultPrompt ? DEFAULT_PROMPT : prompt.strip();

        String answer;
        if (modelClient.supportsVision()) {
            try {
                answer = thinkingEnabled == null
                        ? modelClient.chatWithImages(question, images)
                        : modelClient.chatWithImages(question, images, thinkingEnabled);
                if (answer.contains("[Unsupported Image]") && ocrClient != null) {
                    answer = recognizeViaOcr(defaultPrompt ? DEFAULT_OCR_PROMPT : question, images, thinkingEnabled);
                }
            } catch (ImageRecognitionException e) {
                if (ocrClient == null || !isUnsupportedImageError(e)) {
                    throw e;
                }
                answer = recognizeViaOcr(defaultPrompt ? DEFAULT_OCR_PROMPT : question, images, thinkingEnabled);
            }
        } else {
            answer = recognizeViaOcr(defaultPrompt ? DEFAULT_OCR_PROMPT : question, images, thinkingEnabled);
        }
        if (attachments.size() > maximumImages) {
            answer += "\n\n（本次仅处理前 " + maximumImages + " 张图片。）";
        }
        return answer;
    }

    private String recognizeViaOcr(String question, List<DownloadedImage> images, Boolean thinkingEnabled) {
        if (ocrClient == null) {
            throw new ImageRecognitionException("当前模型不支持图片输入，且未配置可用的 OCR 服务");
        }
        StringBuilder prompt = new StringBuilder();
        prompt.append("用户问题：").append(question).append("\n\n")
                .append("以下是 ").append(images.size())
                .append(" 张图片的 OCR 文字。OCR 可能有错字或遗漏，请结合文字回答，不要虚构图片中不存在的内容。\n");
        boolean hasText = false;
        for (int i = 0; i < images.size(); i++) {
            String text = cleanOcrText(ocrClient.recognizeText(images.get(i)));
            prompt.append("\n【图片 ").append(i + 1).append("】\n");
            if (text.isBlank()) {
                prompt.append("（未识别到文字）\n");
            } else {
                hasText = true;
                if (text.length() > MAX_OCR_CHARACTERS_PER_IMAGE) {
                    text = text.substring(0, MAX_OCR_CHARACTERS_PER_IMAGE);
                    prompt.append(text).append("\n（OCR 文字过长，已截断）\n");
                } else {
                    prompt.append(text).append('\n');
                }
            }
        }
        if (!hasText) {
            return "未从图片中识别到文字，当前模型未直接分析图片内容，因此无法回答。";
        }
        return thinkingEnabled == null
                ? modelClient.chatWithText(prompt.toString())
                : modelClient.chatWithText(prompt.toString(), thinkingEnabled);
    }

    static String cleanOcrText(String text) {
        if (text == null) {
            return "";
        }
        return REF_MARKUP.matcher(BOX_MARKUP.matcher(text).replaceAll("")).replaceAll("").strip();
    }

    private static boolean isUnsupportedImageError(ImageRecognitionException error) {
        String message = error.getMessage() == null ? "" : error.getMessage().toLowerCase();
        return message.contains("unsupported image")
                || (message.contains("image") && (message.contains("not support") || message.contains("unsupported")));
    }
}
