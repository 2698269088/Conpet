package com.conpet.qqbot.command;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Arrays;

public final class LuckService {
    private final Clock clock;

    public LuckService(Clock clock) {
        this.clock = clock;
    }

    public LuckResult today(String groupOpenid, String memberOpenid) {
        LocalDate today = LocalDate.now(clock);
        int score = scoreFor(groupOpenid, memberOpenid, today);
        return new LuckResult(score, comment(score));
    }

    int scoreFor(String groupOpenid, String memberOpenid, LocalDate date) {
        String input = groupOpenid + "\0" + memberOpenid + "\0" + date;
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
            BigInteger value = new BigInteger(1, Arrays.copyOf(hash, 16));
            return value.mod(BigInteger.valueOf(101)).intValue();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("当前 Java 环境不支持 SHA-256", e);
        }
    }

    private static String comment(int score) {
        if (score == 100) {
            return "满分好运！今天值得期待。";
        }
        if (score >= 81) {
            return "运势很旺，记得分享好心情。";
        }
        if (score >= 61) {
            return "好运在线，可以尝试新挑战。";
        }
        if (score >= 41) {
            return "平平顺顺，适合稳步前进。";
        }
        if (score >= 21) {
            return "小有波折，保持耐心。";
        }
        return "今天宜低调，稳住就是胜利。";
    }
}
