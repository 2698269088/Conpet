package com.conpet.qqbot.command;

public final class TextFormatter {
    private TextFormatter() {
    }

    public static String normalizeNickname(String nickname) {
        String normalized = nickname == null ? "群友" : nickname.strip().replaceAll("[\\r\\n]+", " ");
        if (normalized.isBlank()) {
            normalized = "群友";
        }
        int maxCodePoints = 32;
        int count = normalized.codePointCount(0, normalized.length());
        if (count > maxCodePoints) {
            int end = normalized.offsetByCodePoints(0, maxCodePoints);
            normalized = normalized.substring(0, end);
        }
        return normalized;
    }

    public static String escapeMarkdown(String text) {
        return text
                .replace("\\", "\\\\")
                .replace("*", "\\*")
                .replace("_", "\\_")
                .replace("~", "\\~")
                .replace("[", "\\[")
                .replace("]", "\\]")
                .replace("<", "\\<")
                .replace(">", "\\>");
    }

    public static String escapeXmlAttribute(String text) {
        return text
                .replace("&", "&amp;")
                .replace("\"", "&quot;")
                .replace("<", "&lt;")
                .replace(">", "&gt;");
    }
}
