package com.conpet.qqbot.image;

@FunctionalInterface
public interface OcrClient {
    String recognizeText(DownloadedImage image);
}
