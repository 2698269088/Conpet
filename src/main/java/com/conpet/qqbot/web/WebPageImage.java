package com.conpet.qqbot.web;

public record WebPageImage(
        String url,
        String alt,
        String title,
        Integer width,
        Integer height
) {
}
