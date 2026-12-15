package com.conpet.qqbot.storage;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

public final class CheckInRepository {
    public static final int DAILY_POINTS = 10;
    private final BotDatabase database;

    public CheckInRepository(BotDatabase database) {
        this.database = database;
    }

    public CheckInResult checkIn(
            String groupOpenid,
            String memberOpenid,
            String nickname,
            LocalDate date,
            Instant checkedInAt
    ) {
        return database.write(connection -> {
            upsertMember(connection, groupOpenid, memberOpenid, nickname, checkedInAt);
            int inserted;
            try (PreparedStatement statement = connection.prepareStatement("""
                    INSERT INTO check_ins (
                        group_openid, member_openid, check_in_date, points, checked_in_at
                    ) VALUES (?, ?, ?, ?, ?)
                    ON CONFLICT (group_openid, member_openid, check_in_date) DO NOTHING
                    """)) {
                statement.setString(1, groupOpenid);
                statement.setString(2, memberOpenid);
                statement.setString(3, date.toString());
                statement.setInt(4, DAILY_POINTS);
                statement.setString(5, checkedInAt.toString());
                inserted = statement.executeUpdate();
            }
            return totals(connection, groupOpenid, memberOpenid, inserted == 1);
        });
    }

    public List<LeaderboardEntry> leaderboard(String groupOpenid, int limit) {
        if (limit < 1) {
            return List.of();
        }
        return database.read(connection -> {
            try (PreparedStatement statement = connection.prepareStatement("""
                    SELECT c.member_openid, m.nickname,
                           SUM(c.points) AS total_points,
                           COUNT(*) AS total_days,
                           MIN(c.checked_in_at) AS first_check_in_at
                    FROM check_ins c
                    JOIN group_members m
                      ON m.group_openid = c.group_openid
                     AND m.member_openid = c.member_openid
                    WHERE c.group_openid = ?
                    GROUP BY c.member_openid, m.nickname
                    ORDER BY total_points DESC, first_check_in_at ASC, c.member_openid ASC
                    LIMIT ?
                    """)) {
                statement.setString(1, groupOpenid);
                statement.setInt(2, limit);
                try (ResultSet results = statement.executeQuery()) {
                    List<LeaderboardEntry> entries = new ArrayList<>();
                    while (results.next()) {
                        entries.add(new LeaderboardEntry(
                                results.getString("member_openid"), results.getString("nickname"),
                                results.getLong("total_points"), results.getLong("total_days")
                        ));
                    }
                    return List.copyOf(entries);
                }
            }
        });
    }

    private static void upsertMember(
            Connection connection, String groupOpenid, String memberOpenid, String nickname, Instant updatedAt
    ) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                INSERT INTO group_members (group_openid, member_openid, nickname, updated_at)
                VALUES (?, ?, ?, ?)
                ON CONFLICT (group_openid, member_openid) DO UPDATE SET
                    nickname = excluded.nickname,
                    updated_at = excluded.updated_at
                """)) {
            statement.setString(1, groupOpenid);
            statement.setString(2, memberOpenid);
            statement.setString(3, nickname);
            statement.setString(4, updatedAt.toString());
            statement.executeUpdate();
        }
    }

    private static CheckInResult totals(
            Connection connection, String groupOpenid, String memberOpenid, boolean inserted
    ) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                SELECT COALESCE(SUM(points), 0) AS total_points, COUNT(*) AS total_days
                FROM check_ins WHERE group_openid = ? AND member_openid = ?
                """)) {
            statement.setString(1, groupOpenid);
            statement.setString(2, memberOpenid);
            try (ResultSet results = statement.executeQuery()) {
                results.next();
                return new CheckInResult(inserted, inserted ? DAILY_POINTS : 0,
                        results.getLong("total_points"), results.getLong("total_days"));
            }
        }
    }
}
