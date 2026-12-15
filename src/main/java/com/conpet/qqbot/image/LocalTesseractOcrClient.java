package com.conpet.qqbot.image;

import net.sourceforge.tess4j.ITesseract;
import net.sourceforge.tess4j.Tesseract;
import net.sourceforge.tess4j.TesseractException;
import okhttp3.OkHttpClient;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Path;

public final class LocalTesseractOcrClient implements OcrClient {
    private final TessdataManager tessdataManager;
    private final Path tessdataPath;
    private final String language;

    public LocalTesseractOcrClient(
            OkHttpClient httpClient,
            Path tessdataPath,
            String language,
            boolean autoDownload
    ) {
        this.tessdataPath = tessdataPath.toAbsolutePath().normalize();
        this.language = language;
        this.tessdataManager = new TessdataManager(httpClient, tessdataPath, autoDownload);
    }

    @Override
    public String recognizeText(DownloadedImage image) {
        BufferedImage bufferedImage = decode(image);
        tessdataManager.ensureAvailable(language);
        try {
            ITesseract tesseract = new Tesseract();
            tesseract.setDatapath(tessdataPath.toString());
            tesseract.setLanguage(language);
            String text = tesseract.doOCR(bufferedImage);
            return text == null ? "" : text.strip();
        } catch (TesseractException e) {
            throw new ImageRecognitionException("本地 Tesseract OCR 识别失败：" + e.getMessage(), e);
        } catch (UnsatisfiedLinkError e) {
            throw new ImageRecognitionException("本地 Tesseract OCR 原生库加载失败，请检查当前操作系统架构", e);
        }
    }

    private static BufferedImage decode(DownloadedImage image) {
        try {
            BufferedImage bufferedImage = ImageIO.read(new ByteArrayInputStream(image.data()));
            if (bufferedImage == null) {
                throw new ImageRecognitionException("本地 OCR 无法解码图片：" + image.filename());
            }
            return bufferedImage;
        } catch (IOException e) {
            throw new ImageRecognitionException("本地 OCR 解码图片失败：" + image.filename(), e);
        }
    }
}
