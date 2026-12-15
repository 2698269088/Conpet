package com.conpet.qqbot.config;

public record RuntimeConfig(
        int queueCapacity,
        int perGroupAiQueue,
        int commandThreads,
        int aiThreads,
        int qqTimeoutSeconds,
        int searchTimeoutSeconds,
        int modelTimeoutSeconds,
        int retryAttempts,
        int circuitFailureThreshold,
        int circuitOpenSeconds,
        int aiMemberPerMinute,
        int aiGroupPerMinute,
        int searchGroupPerMinute,
        int qqGlobalPerMinute,
        int qqGroupPerMinute
) {
    public static RuntimeConfig defaults() {
        return new RuntimeConfig(200, 10, 4, 2, 30, 20, 90, 2, 3, 60, 5, 20, 5, 25, 15);
    }
}
