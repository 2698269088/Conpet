package com.conpet.qqbot.image;

import com.conpet.qqbot.model.MessageAttachment;
import okhttp3.OkHttpClient;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okio.Buffer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DefaultImageRecognitionServiceTest {
    private MockWebServer server;

    @BeforeEach
    void setUp() throws Exception {
        server = new MockWebServer();
        server.start();
    }

    @AfterEach
    void tearDown() throws Exception {
        server.shutdown();
    }

    @Test
    void visionModelReceivesImagesWithoutCallingOcr() {
        enqueueImage();
        FakeModel model = new FakeModel(true);
        ImageRecognitionService service = service(model, image -> {
            throw new AssertionError("视觉模型不应调用 OCR");
        }, 10);

        String answer = service.recognize("", List.of(attachment("a.jpg")));

        assertEquals("视觉答案", answer);
        assertEquals(1, model.visionCalls);
        assertEquals(1, model.imageCount);
        assertEquals(DefaultImageRecognitionService.DEFAULT_PROMPT, model.lastPrompt);
        assertEquals(0, model.textCalls);
    }

    @Test
    void textModelReceivesCleanedOcrTextInsteadOfImages() {
        enqueueImage();
        FakeModel model = new FakeModel(false);
        ImageRecognitionService service = service(
                model,
                image -> "<｜ref｜>标题<｜/ref｜><｜box｜>[[1,2,3,4]]<｜/box｜>正文",
                10
        );

        String answer = service.recognize("图片讲了什么？", List.of(attachment("a.jpg")));

        assertEquals("文字答案", answer);
        assertEquals(0, model.visionCalls);
        assertEquals(1, model.textCalls);
        assertTrue(model.lastPrompt.contains("图片讲了什么？"));
        assertTrue(model.lastPrompt.contains("标题正文"));
        assertFalse(model.lastPrompt.contains("<｜box｜>"));
    }

    @Test
    void emptyOcrResultDoesNotCallTextModel() {
        enqueueImage();
        FakeModel model = new FakeModel(false);
        ImageRecognitionService service = service(model, image -> "", 10);

        String answer = service.recognize("读取文字", List.of(attachment("a.jpg")));

        assertTrue(answer.contains("未从图片中识别到文字"));
        assertEquals(0, model.textCalls);
    }

    @Test
    void onlyConfiguredNumberOfImagesIsProcessed() {
        enqueueImage();
        enqueueImage();
        FakeModel model = new FakeModel(true);
        ImageRecognitionService service = service(model, image -> "", 2);

        String answer = service.recognize("描述", List.of(
                attachment("1.jpg"), attachment("2.jpg"), attachment("3.jpg")
        ));

        assertEquals(2, model.imageCount);
        assertTrue(answer.contains("仅处理前 2 张"));
    }

    @Test
    void propagatesGroupThinkingSwitchToImageAndOcrModelCalls() {
        enqueueImage();
        FakeModel visionModel = new FakeModel(true);
        service(visionModel, image -> "", 2).recognize("描述", List.of(attachment("a.jpg")), true);
        assertEquals(Boolean.TRUE, visionModel.lastThinking);

        enqueueImage();
        FakeModel textModel = new FakeModel(false);
        service(textModel, image -> "图片文字", 2).recognize("总结", List.of(attachment("b.jpg")), false);
        assertEquals(Boolean.FALSE, textModel.lastThinking);
    }

    private ImageRecognitionService service(FakeModel model, OcrClient ocrClient, int maxImages) {
        return new DefaultImageRecognitionService(
                new ImageDownloader(new OkHttpClient(), 1), model, ocrClient, maxImages
        );
    }

    private void enqueueImage() {
        server.enqueue(new MockResponse().setBody(new Buffer().write(new byte[]{
                (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0x00
        })));
    }

    private MessageAttachment attachment(String filename) {
        return new MessageAttachment(server.url("/" + filename).toString(), "image/jpeg", filename, 0, 0, 4);
    }

    private static final class FakeModel implements ChatModelClient {
        private final boolean supportsVision;
        private int visionCalls;
        private int textCalls;
        private int imageCount;
        private String lastPrompt;
        private Boolean lastThinking;

        private FakeModel(boolean supportsVision) {
            this.supportsVision = supportsVision;
        }

        @Override
        public boolean supportsVision() {
            return supportsVision;
        }

        @Override
        public String chatWithImages(String prompt, List<DownloadedImage> images) {
            visionCalls++;
            imageCount = images.size();
            lastPrompt = prompt;
            return "视觉答案";
        }

        @Override
        public String chatWithImages(String prompt, List<DownloadedImage> images, boolean thinkingEnabled) {
            lastThinking = thinkingEnabled;
            return chatWithImages(prompt, images);
        }

        @Override
        public String chatWithText(String prompt) {
            textCalls++;
            lastPrompt = prompt;
            return "文字答案";
        }

        @Override
        public String chatWithText(String prompt, boolean thinkingEnabled) {
            lastThinking = thinkingEnabled;
            return chatWithText(prompt);
        }
    }
}
