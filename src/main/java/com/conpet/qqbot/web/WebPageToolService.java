package com.conpet.qqbot.web;

import com.conpet.qqbot.config.RuntimeConfig;
import com.conpet.qqbot.resilience.TokenBucketRateLimiter;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

public final class WebPageToolService {
    private final WebPageParser parser;
    private final ObjectMapper objectMapper;
    private final TokenBucketRateLimiter rateLimiter;
    private final RuntimeConfig runtime;

    public WebPageToolService(
            WebPageParser parser,
            ObjectMapper objectMapper,
            TokenBucketRateLimiter rateLimiter,
            RuntimeConfig runtime
    ) {
        this.parser = parser;
        this.objectMapper = objectMapper;
        this.rateLimiter = rateLimiter;
        this.runtime = runtime;
    }

    public WebPageContent fetch(String groupOpenid, String url) {
        if (url == null || url.isBlank()) {
            throw new WebPageParseException("网页链接不能为空");
        }
        if (!rateLimiter.tryAcquire("page:" + groupOpenid, runtime.searchGroupPerMinute())) {
            throw new WebPageParseException("网页解析请求过于频繁，请稍后再试");
        }
        return parser.parse(url);
    }

    public String asToolJson(WebPageContent page) {
        ObjectNode root = objectMapper.createObjectNode();
        root.put("url", page.url());
        root.put("title", page.title());
        root.put("description", page.description());
        root.put("text", page.text());
        root.put("truncated", page.truncated());
        ArrayNode images = root.putArray("images");
        for (WebPageImage image : page.images()) {
            ObjectNode node = images.addObject();
            node.put("url", image.url());
            node.put("alt", image.alt());
            node.put("title", image.title());
            if (image.width() != null) {
                node.put("width", image.width());
            }
            if (image.height() != null) {
                node.put("height", image.height());
            }
        }
        return root.toString();
    }

    public String appendImages(String answer, WebPageContent page) {
        String body = answer == null ? "" : answer.strip();
        if (page.images().isEmpty()) {
            return body;
        }
        StringBuilder result = new StringBuilder(body);
        result.append("\n\n**页面图片**");
        int count = 0;
        for (WebPageImage image : page.images()) {
            if (count++ >= 5) {
                break;
            }
            String label = !image.alt().isBlank() ? image.alt() : !image.title().isBlank()
                    ? image.title() : "图片 " + count;
            label = label.replace("[", "").replace("]", "").replace("\n", " ");
            result.append('\n').append(count).append(". [").append(label).append("](")
                    .append(image.url().replace(" ", "%20").replace(")", "%29")).append(')');
        }
        return result.toString();
    }

    public String raw(WebPageContent page) {
        StringBuilder text = new StringBuilder();
        if (!page.title().isBlank()) {
            text.append("# ").append(page.title()).append("\n\n");
        }
        text.append(page.text());
        return appendImages(text.toString(), page);
    }

    public static String firstUrl(String text) {
        if (text == null) {
            return null;
        }
        java.util.regex.Matcher matcher = java.util.regex.Pattern
                .compile("https?://[^\\s<>\"'，。！？、）】]+", java.util.regex.Pattern.CASE_INSENSITIVE)
                .matcher(text);
        if (!matcher.find()) {
            return null;
        }
        String url = matcher.group();
        while (!url.isEmpty() && ".,;:!?)]}".indexOf(url.charAt(url.length() - 1)) >= 0) {
            url = url.substring(0, url.length() - 1);
        }
        return url;
    }

}
