package com.conpet.qqbot.storage;

public record CheckInResult(
        boolean firstCheckInToday,
        int pointsAwarded,
        long totalPoints,
        long totalDays
) {
}
