package com.conpet.qqbot.image;

import java.util.Base64;

public record DownloadedImage(String filename, String mediaType, byte[] data) {
    public String dataUrl() {
        return "data:" + mediaType + ";base64," + Base64.getEncoder().encodeToString(data);
    }
}
