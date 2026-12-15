package com.conpet.qqbot.resilience;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class TokenBucketRateLimiter {
    private final Map<String, Bucket> buckets = new ConcurrentHashMap<>();

    public boolean tryAcquire(String key, int permitsPerMinute) {
        long now = System.nanoTime();
        Bucket bucket = buckets.computeIfAbsent(key + ":" + permitsPerMinute,
                ignored -> new Bucket(permitsPerMinute, now));
        synchronized (bucket) {
            double elapsedMinutes = (now - bucket.updatedAt) / 60_000_000_000.0;
            bucket.tokens = Math.min(permitsPerMinute, bucket.tokens + elapsedMinutes * permitsPerMinute);
            bucket.updatedAt = now;
            if (bucket.tokens < 1) {
                return false;
            }
            bucket.tokens -= 1;
            return true;
        }
    }

    private static final class Bucket {
        private double tokens;
        private long updatedAt;

        private Bucket(int capacity, long now) {
            this.tokens = capacity;
            this.updatedAt = now;
        }
    }
}
