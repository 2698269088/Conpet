package com.conpet.qqbot.qq;

public final class ReconnectBackoff {
    private final long initialMillis;
    private final long maximumMillis;
    private int attempts;

    public ReconnectBackoff(long initialMillis, long maximumMillis) {
        if (initialMillis <= 0 || maximumMillis < initialMillis) {
            throw new IllegalArgumentException("无效的重连退避参数");
        }
        this.initialMillis = initialMillis;
        this.maximumMillis = maximumMillis;
    }

    public synchronized long nextDelayMillis() {
        long delay = initialMillis;
        for (int i = 0; i < attempts && delay < maximumMillis; i++) {
            delay = Math.min(maximumMillis, delay * 2);
        }
        attempts++;
        return delay;
    }

    public synchronized void reset() {
        attempts = 0;
    }
}
