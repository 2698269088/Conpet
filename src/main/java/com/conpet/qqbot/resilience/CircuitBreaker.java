package com.conpet.qqbot.resilience;

import java.time.Clock;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

public final class CircuitBreaker {
    private final int failureThreshold;
    private final long openMillis;
    private final Clock clock;
    private final Map<String, State> states = new ConcurrentHashMap<>();

    public CircuitBreaker(int failureThreshold, int openSeconds, Clock clock) {
        this.failureThreshold = failureThreshold;
        this.openMillis = openSeconds * 1000L;
        this.clock = clock;
    }

    public void beforeRequest(String key) {
        State state = states.get(key);
        if (state == null) {
            return;
        }
        synchronized (state) {
            if (state.failures < failureThreshold) {
                return;
            }
            long now = clock.millis();
            if (now < state.openUntil) {
                throw new CircuitOpenException("服务暂时熔断：" + key);
            }
            if (!state.halfOpenInFlight.compareAndSet(false, true)) {
                throw new CircuitOpenException("服务正在等待半开探测：" + key);
            }
        }
    }

    public void onSuccess(String key) {
        states.remove(key);
    }

    public void onFailure(String key) {
        State state = states.computeIfAbsent(key, ignored -> new State());
        synchronized (state) {
            state.failures++;
            state.halfOpenInFlight.set(false);
            if (state.failures >= failureThreshold) {
                state.openUntil = clock.millis() + openMillis;
            }
        }
    }

    public String status(String key) {
        State state = states.get(key);
        if (state == null || state.failures < failureThreshold) {
            return "CLOSED";
        }
        return state.openUntil > clock.millis() ? "OPEN" : "HALF_OPEN";
    }

    private static final class State {
        private int failures;
        private long openUntil;
        private final AtomicBoolean halfOpenInFlight = new AtomicBoolean();
    }
}
