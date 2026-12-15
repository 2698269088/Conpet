package com.conpet.qqbot.search;

import com.fasterxml.jackson.databind.JsonNode;

final class SearchSupport {
    private SearchSupport() {
    }

    static String validate(String query, int count) {
        if (query == null || query.isBlank()) {
            throw new IllegalArgumentException("搜索词不能为空");
        }
        String normalized = query.strip();
        if (normalized.codePointCount(0, normalized.length()) > 128) {
            throw new IllegalArgumentException("搜索词不能超过 128 个 Unicode 字符");
        }
        if (count < 1 || count > 50) {
            throw new IllegalArgumentException("搜索返回条数必须在 1～50 之间");
        }
        return normalized;
    }

    static String requireApiKey(String apiKey, String provider) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalArgumentException("未配置 " + provider + " API Key");
        }
        return apiKey.strip();
    }

    static String normalizeBaseUrl(String baseUrl) {
        if (baseUrl == null || baseUrl.isBlank()) {
            throw new IllegalArgumentException("搜索接口 Base URL 不能为空");
        }
        String normalized = baseUrl.strip();
        return normalized.endsWith("/") ? normalized.substring(0, normalized.length() - 1) : normalized;
    }

    static String text(JsonNode node, String field) {
        JsonNode value = node.path(field);
        return value.isNull() || value.isMissingNode() ? "" : value.asText("");
    }

    static Double decimal(JsonNode node, String field) {
        return node.hasNonNull(field) ? node.path(field).asDouble() : null;
    }

    static Integer integer(JsonNode node, String field) {
        return node.hasNonNull(field) ? node.path(field).asInt() : null;
    }
}
