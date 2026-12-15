package com.conpet.qqbot.image;

import com.conpet.qqbot.model.MessageAttachment;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

public final class ImageDownloader {
    private final OkHttpClient httpClient;
    private final int maximumBytes;

    public ImageDownloader(OkHttpClient httpClient, int maximumMegaBytes) {
        this.httpClient = httpClient;
        this.maximumBytes = maximumMegaBytes * 1024 * 1024;
    }

    public List<DownloadedImage> download(List<MessageAttachment> attachments, int maximumImages) {
        List<DownloadedImage> images = new ArrayList<>();
        attachments.stream().filter(MessageAttachment::isImage).limit(maximumImages).forEach(
                attachment -> images.add(download(attachment))
        );
        return List.copyOf(images);
    }

    public DownloadedImage download(MessageAttachment attachment) {
        HttpUrl url = HttpUrl.parse(attachment.url());
        if (url == null || !("http".equals(url.scheme()) || "https".equals(url.scheme()))) {
            throw new ImageRecognitionException("图片下载地址无效");
        }
        if (attachment.size() > maximumBytes) {
            throw new ImageRecognitionException("图片超过大小限制：" + attachment.filename());
        }

        try (Response response = httpClient.newCall(new Request.Builder().url(url).get().build()).execute()) {
            if (!response.isSuccessful()) {
                throw new ImageRecognitionException("下载图片失败，HTTP " + response.code());
            }
            ResponseBody body = response.body();
            if (body == null) {
                throw new ImageRecognitionException("下载图片失败：响应为空");
            }
            if (body.contentLength() > maximumBytes) {
                throw new ImageRecognitionException("图片超过大小限制：" + attachment.filename());
            }
            byte[] data = readLimited(body.byteStream());
            String mediaType = detectMediaType(data);
            if (mediaType == null) {
                throw new ImageRecognitionException("仅支持 JPEG、PNG、GIF 和 WebP 图片");
            }
            return new DownloadedImage(filename(attachment.filename(), mediaType), mediaType, data);
        } catch (IOException e) {
            throw new ImageRecognitionException("下载图片时发生网络错误", e);
        }
    }

    private byte[] readLimited(InputStream input) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int total = 0;
        int read;
        while ((read = input.read(buffer)) != -1) {
            total += read;
            if (total > maximumBytes) {
                throw new ImageRecognitionException("图片超过大小限制");
            }
            output.write(buffer, 0, read);
        }
        return output.toByteArray();
    }

    static String detectMediaType(byte[] data) {
        if (startsWith(data, 0xFF, 0xD8, 0xFF)) {
            return "image/jpeg";
        }
        if (startsWith(data, 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)) {
            return "image/png";
        }
        if (data.length >= 6 && data[0] == 'G' && data[1] == 'I' && data[2] == 'F' && data[3] == '8') {
            return "image/gif";
        }
        if (data.length >= 12
                && data[0] == 'R' && data[1] == 'I' && data[2] == 'F' && data[3] == 'F'
                && data[8] == 'W' && data[9] == 'E' && data[10] == 'B' && data[11] == 'P') {
            return "image/webp";
        }
        return null;
    }

    private static boolean startsWith(byte[] data, int... prefix) {
        if (data.length < prefix.length) {
            return false;
        }
        for (int i = 0; i < prefix.length; i++) {
            if ((data[i] & 0xFF) != prefix[i]) {
                return false;
            }
        }
        return true;
    }

    private static String filename(String original, String mediaType) {
        String filename = original == null || original.isBlank() ? "image" : original.strip();
        filename = filename.replaceAll("[\\r\\n\"\\\\/]", "_");
        if (filename.length() > 128) {
            filename = filename.substring(0, 128);
        }
        if (filename.contains(".")) {
            return filename;
        }
        return filename + switch (mediaType) {
            case "image/jpeg" -> ".jpg";
            case "image/png" -> ".png";
            case "image/gif" -> ".gif";
            case "image/webp" -> ".webp";
            default -> "";
        };
    }
}
