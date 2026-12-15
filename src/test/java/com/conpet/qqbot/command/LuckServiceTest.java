package com.conpet.qqbot.command;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LuckServiceTest {
    private final Clock clock = Clock.fixed(
            Instant.parse("2026-12-14T16:00:00Z"),
            CheckInService.BUSINESS_ZONE
    );
    private final LuckService service = new LuckService(clock);

    @Test
    void scoreIsStableForGroupMemberAndDate() {
        LuckResult first = service.today("group-a", "member-a");
        LuckResult second = service.today("group-a", "member-a");

        assertEquals(first, second);
        assertTrue(first.score() >= 0 && first.score() <= 100);
        assertEquals(97, service.scoreFor("group-a", "member-a", LocalDate.of(2026, 12, 15)));
    }

    @Test
    void differentDateUsesANewDeterministicInput() {
        int first = service.scoreFor("group-a", "member-a", LocalDate.of(2026, 12, 15));
        int next = service.scoreFor("group-a", "member-a", LocalDate.of(2026, 12, 16));
        assertEquals(97, first);
        assertEquals(41, next);
    }
}
