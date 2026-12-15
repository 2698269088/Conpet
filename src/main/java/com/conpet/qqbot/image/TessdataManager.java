package com.conpet.qqbot.image;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

final class TessdataManager {
    static final String DEFAULT_MODEL_BASE_URL =
            "https://raw.githubusercontent.com/tesseract-ocr/tessdata_fast/main";
    private static final int MAX_MODEL_BYTES = 64 * 1024 * 1024;

    private final OkHttpClient httpClient;
    private final Path tessdataPath;
    private final boolean autoDownload;
    private final String modelBaseUrl;

    TessdataManager(OkHttpClient httpClient, Path tessdataPath, boolean autoDownload) {
        this(httpClient, tessdataPath, autoDownload, DEFAULT_MODEL_BASE_URL);
    }

    TessdataManager(OkHttpClient httpClient, Path tessdataPath, boolean autoDownload, String modelBaseUrl) {
        this.httpClient = httpClient;
        this.tessdataPath = tessdataPath.toAbsolutePath().normalize();
        this.autoDownload = autoDownload;
        this.modelBaseUrl = modelBaseUrl.endsWith("/")
                ? modelBaseUrl.substring(0, modelBaseUrl.length() - 1)
                : modelBaseUrl;
    }

    synchronized void ensureAvailable(String languages) {
        try {
            Files.createDirectories(tessdataPath);
            for (String language : languages.split("\\+")) {
                Path model = tessdataPath.resolve(language + ".traineddata");
                if (Files.isRegularFile(model) && Files.size(model) > 0) {
                    continue;
                }
                if (!autoDownload) {
                    throw new ImageRecognitionException(
                            "缺少本地 OCR 语言包：" + model + "，请放入语言包或开启 image.ocr.auto-download"
                    );
                }
                download(language, model);
            }
        } catch (IOException e) {
            throw new ImageRecognitionException("准备本地 OCR 语言包失败", e);
        }
    }

    private void download(String language, Path target) {
        Request request = new Request.Builder()
                .url(modelBaseUrl + "/" + language + ".traineddata")
                .get()
                .build();
        Path temporary = null;
        try {
            Files.createDirectories(tessdataPath);
            temporary = Files.createTempFile(tessdataPath, language + "-", ".tmp");
            try (Response response = httpClient.newCall(request).execute()) {
                if (!response.isSuccessful()) {
                    throw new ImageRecognitionException(
                            "下载本地 OCR 语言包失败，HTTP " + response.code() + "：" + language
                    );
                }
                ResponseBody body = response.body();
                if (body == null || body.contentLength() > MAX_MODEL_BYTES) {
                    throw new ImageRecognitionException("本地 OCR 语言包响应无效：" + language);
                }
                byte[] data = readLimited(body.byteStream());
                if (data.length < 1024) {
                    throw new ImageRecognitionException("下载的本地 OCR 语言包内容无效：" + language);
                }
                Files.write(temporary, data);
            }
            moveIntoPlace(temporary, target);
            temporary = null;
        } catch (IOException e) {
            throw new ImageRecognitionException("下载本地 OCR 语言包时发生网络或文件错误：" + language, e);
        } finally {
            if (temporary != null) {
                try {
                    Files.deleteIfExists(temporary);
                } catch (IOException ignored) {
                    // 临时文件清理由操作系统后续处理。
                }
            }
        }
    }

    private static byte[] readLimited(InputStream input) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int total = 0;
        int read;
        while ((read = input.read(buffer)) != -1) {
            total += read;
            if (total > MAX_MODEL_BYTES) {
                throw new ImageRecognitionException("本地 OCR 语言包超过大小限制");
            }
            output.write(buffer, 0, read);
        }
        return output.toByteArray();
    }

    private static void moveIntoPlace(Path source, Path target) throws IOException {
        try {
            Files.move(source, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
