package com.conpet.qqbot.message;

public record PipelineStats(
        int commandQueued,
        int aiQueued,
        int activeGroups
) {
}
