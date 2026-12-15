package com.conpet.qqbot.command;

import com.conpet.qqbot.model.GroupMessageEvent;
import com.conpet.qqbot.storage.CheckInRepository;
import com.conpet.qqbot.storage.CheckInResult;
import com.conpet.qqbot.storage.LeaderboardEntry;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

public final class CheckInService {
    public static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Shanghai");

    private final CheckInRepository repository;
    private final Clock clock;

    public CheckInService(CheckInRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    public CheckInResult checkIn(GroupMessageEvent event) {
        Instant now = clock.instant();
        LocalDate today = LocalDate.now(clock);
        return repository.checkIn(
                event.groupOpenid(),
                event.memberOpenid(),
                TextFormatter.normalizeNickname(event.nickname()),
                today,
                now
        );
    }

    public List<LeaderboardEntry> leaderboard(String groupOpenid) {
        return repository.leaderboard(groupOpenid, 10);
    }

    public static Clock systemClock() {
        return Clock.system(BUSINESS_ZONE);
    }
}
