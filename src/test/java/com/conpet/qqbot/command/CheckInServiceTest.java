package com.conpet.qqbot.command;

import com.conpet.qqbot.model.GroupMessageEvent;
import com.conpet.qqbot.storage.BotDatabase;
import com.conpet.qqbot.storage.CheckInRepository;
import com.conpet.qqbot.storage.CheckInResult;
import com.conpet.qqbot.storage.LeaderboardEntry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CheckInServiceTest {
    private static final Instant START = Instant.parse("2026-12-14T16:00:00Z");

    @TempDir
    Path tempDir;
    private BotDatabase database;
    private CheckInRepository repository;

    @BeforeEach
    void setUp() {
        database = new BotDatabase(tempDir.resolve("check-in.db"));
        repository = new CheckInRepository(database);
    }

    @AfterEach
    void tearDown() {
        database.close();
    }

    @Test
    void firstCheckInAwardsPointsAndDuplicateDoesNot() {
        CheckInService service = serviceAt(START);
        GroupMessageEvent event = event("group-a", "member-a");

        CheckInResult first = service.checkIn(event);
        CheckInResult duplicate = service.checkIn(event);

        assertTrue(first.firstCheckInToday());
        assertEquals(10, first.pointsAwarded());
        assertEquals(10, first.totalPoints());
        assertEquals(1, first.totalDays());
        assertFalse(duplicate.firstCheckInToday());
        assertEquals(0, duplicate.pointsAwarded());
        assertEquals(10, duplicate.totalPoints());
        assertEquals(1, duplicate.totalDays());
    }

    @Test
    void nextDayAndDifferentGroupsAreIndependent() {
        GroupMessageEvent groupA = event("group-a", "member-a");
        GroupMessageEvent groupB = event("group-b", "member-a");
        serviceAt(START).checkIn(groupA);
        CheckInResult nextDay = serviceAt(START).checkIn(groupB);

        Clock nextDayClock = Clock.fixed(START.plus(Duration.ofDays(1)), CheckInService.BUSINESS_ZONE);
        CheckInResult followingDay = new CheckInService(repository, nextDayClock).checkIn(groupA);

        assertEquals(10, nextDay.totalPoints());
        assertEquals(20, followingDay.totalPoints());
        assertEquals(2, followingDay.totalDays());
        assertEquals(1, serviceAt(START).leaderboard("group-a").size());
        assertEquals(1, serviceAt(START).leaderboard("group-b").size());
    }

    @Test
    void leaderboardIsLimitedToTenAndUsesStableTieBreakers() {
        LocalDate date = LocalDate.of(2026, 12, 15);
        for (int i = 0; i < 12; i++) {
            repository.checkIn("group-a", "member-" + i, "成员" + i, date, START.plusSeconds(i));
        }

        List<LeaderboardEntry> tied = repository.leaderboard("group-a", 10);
        assertEquals(10, tied.size());
        assertEquals("member-0", tied.get(0).memberOpenid());
        assertEquals("member-9", tied.get(9).memberOpenid());

        repository.checkIn("group-a", "member-11", "成员11", date.plusDays(1), START.plus(Duration.ofDays(1)));
        List<LeaderboardEntry> ranked = repository.leaderboard("group-a", 10);
        assertEquals("member-11", ranked.get(0).memberOpenid());
        assertEquals(20, ranked.get(0).totalPoints());
        assertEquals(2, ranked.get(0).totalDays());
        assertEquals("member-0", ranked.get(1).memberOpenid());
    }

    private CheckInService serviceAt(Instant instant) {
        return new CheckInService(repository, Clock.fixed(instant, CheckInService.BUSINESS_ZONE));
    }

    private static GroupMessageEvent event(String group, String member) {
        return new GroupMessageEvent("message-" + member, group, member, "测试成员", "/签到", true);
    }
}
