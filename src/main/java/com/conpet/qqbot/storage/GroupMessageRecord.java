package com.conpet.qqbot.storage;

import java.time.Instant;

public record GroupMessageRecord(
        String messageId,
        String memberOpenid,
        String nickname,
        String content,
        Instant createdAt,
        long databaseId,
        String role
) {
    public GroupMessageRecord(
            String messageId,
            String memberOpenid,
            String nickname,
            String content,
            Instant createdAt
    ) {
        this(messageId, memberOpenid, nickname, content, createdAt, 0, "user");
    }

    public GroupMessageRecord(
            String messageId,
            String memberOpenid,
            String nickname,
            String content,
            Instant createdAt,
            long databaseId
    ) {
        this(messageId, memberOpenid, nickname, content, createdAt, databaseId, "user");
    }
}
