package com.conpet.qqbot.image;

import com.conpet.qqbot.model.MessageAttachment;
import okhttp3.OkHttpClient;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okio.Buffer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ImageDownloaderTest {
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
    void downloadsImageAndDetectsActualMediaType() {
        server.enqueue(new MockResponse().setBody(new Buffer().write(new byte[]{
                (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0x00
        })));
        ImageDownloader downloader = new ImageDownloader(new OkHttpClient(), 1);

        DownloadedImage image = downloader.download(attachment("photo", 4));

        assertEquals("image/jpeg", image.mediaType());
        assertEquals("photo.jpg", image.filename());
        assertEquals(4, image.data().length);
    }

    @Test
    void rejectsUnsupportedContentAndOversizedAttachment() {
        server.enqueue(new MockResponse().setBody("not-an-image"));
        ImageDownloader downloader = new ImageDownloader(new OkHttpClient(), 1);
        assertThrows(ImageRecognitionException.class, () -> downloader.download(attachment("fake.jpg", 12)));

        MessageAttachment oversized = attachment("large.jpg", 2L * 1024 * 1024);
        assertThrows(ImageRecognitionException.class, () -> downloader.download(oversized));
    }

    private MessageAttachment attachment(String filename, long size) {
        return new MessageAttachment(
                server.url("/image").toString(), "image/jpeg", filename, 0, 0, size
        );
    }
}
