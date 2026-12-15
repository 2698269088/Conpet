package com.conpet.qqbot.web;

import java.util.List;

public record WebPageContent(
        String url,
        String title,
        String description,
        String text,
        List<WebPageImage> images,
        boolean truncated
) {
    public WebPageContent {
        images = images == null ? List.of() : List.copyOf(images);
    }
}
