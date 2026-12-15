package com.conpet.qqbot.storage;

public record LeaderboardEntry(
        String memberOpenid,
        String nickname,
        long totalPoints,
        long totalDays
) {
}
