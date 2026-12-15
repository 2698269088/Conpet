package com.conpet.qqbot.image;

import okhttp3.OkHttpClient;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okio.Buffer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TessdataManagerTest {
    @TempDir
    Path tempDir;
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
    void downloadsMissingLanguagesOnceAndReusesLocalFiles() {
        server.enqueue(new MockResponse().setBody(new Buffer().write(new byte[2048])));
        server.enqueue(new MockResponse().setBody(new Buffer().write(new byte[2048])));
        Path tessdata = tempDir.resolve("tessdata");
        TessdataManager manager = new TessdataManager(
                new OkHttpClient(), tessdata, true, server.url("/").toString()
        );

        manager.ensureAvailable("chi_sim+eng");
        manager.ensureAvailable("chi_sim+eng");

        assertEquals(2, server.getRequestCount());
        assertTrue(Files.exists(tessdata.resolve("chi_sim.traineddata")));
        assertTrue(Files.exists(tessdata.resolve("eng.traineddata")));
    }

    @Test
    void disabledAutoDownloadReturnsActionableError() {
        TessdataManager manager = new TessdataManager(
                new OkHttpClient(), tempDir.resolve("missing"), false, server.url("/").toString()
        );

        ImageRecognitionException error = assertThrows(
                ImageRecognitionException.class,
                () -> manager.ensureAvailable("chi_sim")
        );

        assertTrue(error.getMessage().contains("auto-download"));
        assertEquals(0, server.getRequestCount());
    }
}
