package com.conpet.qqbot.storage;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

public final class GroupMessageRepository {
    public static final int HISTORY_LIMIT = 100;
    private final BotDatabase database;

    public GroupMessageRepository(BotDatabase database) {
        this.database = database;
        database.write(connection -> {
            initialize(connection);
            return null;
        });
    }

    private static void initialize(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS group_activations (
                        group_openid TEXT PRIMARY KEY,
                        activated_by TEXT NOT NULL,
                        activated_at TEXT NOT NULL,
                        recording_enabled INTEGER NOT NULL DEFAULT 1
                    )
                    """);
            statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS group_contexts (
                        group_openid TEXT PRIMARY KEY,
                        summary TEXT NOT NULL,
                        updated_at TEXT NOT NULL,
                        context_generation INTEGER NOT NULL DEFAULT 0
                    )
                    """);
        }
        ensureColumn(connection, "group_activations", "recording_enabled", "INTEGER NOT NULL DEFAULT 1");
        ensureColumn(connection, "group_contexts", "context_generation", "INTEGER NOT NULL DEFAULT 0");
        ensureColumn(connection, "group_contexts", "thinking_override", "INTEGER");
    }

    public boolean thinkingEnabled(String groupOpenid, boolean defaultValue) {
        return database.read(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "SELECT thinking_override FROM group_contexts WHERE group_openid = ?"
            )) {
                statement.setString(1, groupOpenid);
                try (ResultSet results = statement.executeQuery()) {
                    if (!results.next()) {
                        return defaultValue;
                    }
                    int value = results.getInt(1);
                    return results.wasNull() ? defaultValue : value == 1;
                }
            }
        });
    }

    public void setThinkingOverride(String groupOpenid, Boolean enabled) {
        database.write(connection -> {
            if (enabled == null) {
                try (PreparedStatement statement = connection.prepareStatement(
                        "UPDATE group_contexts SET thinking_override = NULL WHERE group_openid = ?"
                )) {
                    statement.setString(1, groupOpenid);
                    statement.executeUpdate();
                }
                return null;
            }
            try (PreparedStatement statement = connection.prepareStatement("""
                    INSERT INTO group_contexts (
                        group_openid, summary, updated_at, context_generation, thinking_override
                    ) VALUES (?, '', ?, 0, ?)
                    ON CONFLICT (group_openid) DO UPDATE SET
                        thinking_override = excluded.thinking_override
                    """)) {
                statement.setString(1, groupOpenid);
                statement.setString(2, Instant.EPOCH.toString());
                statement.setInt(3, enabled ? 1 : 0);
                statement.executeUpdate();
            }
            return null;
        });
    }

    public boolean isActivated(String groupOpenid) {
        return database.read(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "SELECT 1 FROM group_activations WHERE group_openid = ?"
            )) {
                statement.setString(1, groupOpenid);
                try (ResultSet results = statement.executeQuery()) {
                    return results.next();
                }
            }
        });
    }

    public boolean isRecordingEnabled(String groupOpenid) {
        return database.read(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "SELECT recording_enabled FROM group_activations WHERE group_openid = ?"
            )) {
                statement.setString(1, groupOpenid);
                try (ResultSet results = statement.executeQuery()) {
                    return results.next() && results.getInt(1) == 1;
                }
            }
        });
    }

    public void setRecordingEnabled(String groupOpenid, boolean enabled) {
        database.write(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "UPDATE group_activations SET recording_enabled = ? WHERE group_openid = ?"
            )) {
                statement.setInt(1, enabled ? 1 : 0);
                statement.setString(2, groupOpenid);
                statement.executeUpdate();
            }
            return null;
        });
    }

    public void activate(String groupOpenid, String memberOpenid, Instant activatedAt) {
        database.write(connection -> {
            createMessageTable(connection);
            try (PreparedStatement statement = connection.prepareStatement("""
                    INSERT OR IGNORE INTO group_activations (
                        group_openid, activated_by, activated_at, recording_enabled
                    ) VALUES (?, ?, ?, 1)
                    """)) {
                statement.setString(1, groupOpenid);
                statement.setString(2, memberOpenid);
                statement.setString(3, activatedAt.toString());
                statement.executeUpdate();
            }
            return null;
        });
    }

    private static void createMessageTable(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS group_messages (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        group_openid TEXT NOT NULL,
                        message_id TEXT NOT NULL UNIQUE,
                        member_openid TEXT NOT NULL,
                        nickname TEXT NOT NULL,
                        content TEXT NOT NULL,
                        created_at TEXT NOT NULL,
                        role TEXT NOT NULL DEFAULT 'user'
                    )
                    """);
            statement.executeUpdate("""
                    CREATE INDEX IF NOT EXISTS idx_group_messages_group_id
                    ON group_messages (group_openid, id DESC)
                    """);
        }
        ensureColumn(connection, "group_messages", "role", "TEXT NOT NULL DEFAULT 'user'");
    }

    public void append(GroupMessageRecord record, String groupOpenid) {
        database.write(connection -> {
            try (PreparedStatement statement = connection.prepareStatement("""
                    INSERT OR IGNORE INTO group_messages (
                        group_openid, message_id, member_openid, nickname, content, created_at, role
                    ) VALUES (?, ?, ?, ?, ?, ?, ?)
                    """)) {
                statement.setString(1, groupOpenid);
                statement.setString(2, record.messageId());
                statement.setString(3, record.memberOpenid());
                statement.setString(4, record.nickname());
                statement.setString(5, record.content());
                statement.setString(6, record.createdAt().toString());
                statement.setString(7, record.role());
                statement.executeUpdate();
            }
            return null;
        });
    }

    public void prune(String groupOpenid) {
        database.write(connection -> {
            try (PreparedStatement statement = connection.prepareStatement("""
                    DELETE FROM group_messages
                    WHERE group_openid = ?
                      AND id NOT IN (
                          SELECT id FROM group_messages
                          WHERE group_openid = ? ORDER BY id DESC LIMIT ?
                      )
                    """)) {
                statement.setString(1, groupOpenid);
                statement.setString(2, groupOpenid);
                statement.setInt(3, HISTORY_LIMIT);
                statement.executeUpdate();
            }
            return null;
        });
    }

    public List<GroupMessageRecord> recent(String groupOpenid) {
        return database.read(connection -> {
            try (PreparedStatement exists = connection.prepareStatement(
                    "SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = 'group_messages'"
            ); ResultSet tables = exists.executeQuery()) {
                if (!tables.next()) {
                    return List.of();
                }
            }
            try (PreparedStatement statement = connection.prepareStatement("""
                    SELECT id, message_id, member_openid, nickname, content, created_at, role
                    FROM (
                        SELECT id, message_id, member_openid, nickname, content, created_at, role
                        FROM group_messages WHERE group_openid = ?
                        ORDER BY id DESC LIMIT ?
                    ) ORDER BY id ASC
                    """)) {
                statement.setString(1, groupOpenid);
                statement.setInt(2, HISTORY_LIMIT);
                try (ResultSet results = statement.executeQuery()) {
                    return records(results);
                }
            }
        });
    }

    public int count(String groupOpenid) {
        return database.read(connection -> {
            try (PreparedStatement exists = connection.prepareStatement(
                    "SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = 'group_messages'"
            ); ResultSet tables = exists.executeQuery()) {
                if (!tables.next()) {
                    return 0;
                }
            }
            try (PreparedStatement statement = connection.prepareStatement(
                    "SELECT COUNT(*) FROM group_messages WHERE group_openid = ?"
            )) {
                statement.setString(1, groupOpenid);
                try (ResultSet results = statement.executeQuery()) {
                    results.next();
                    return results.getInt(1);
                }
            }
        });
    }

    public List<GroupMessageRecord> oldest(String groupOpenid, int limit) {
        return database.read(connection -> {
            try (PreparedStatement statement = connection.prepareStatement("""
                    SELECT id, message_id, member_openid, nickname, content, created_at, role
                    FROM group_messages WHERE group_openid = ?
                    ORDER BY id ASC LIMIT ?
                    """)) {
                statement.setString(1, groupOpenid);
                statement.setInt(2, limit);
                try (ResultSet results = statement.executeQuery()) {
                    return records(results);
                }
            }
        });
    }

    private static List<GroupMessageRecord> records(ResultSet results) throws SQLException {
        List<GroupMessageRecord> records = new ArrayList<>();
        while (results.next()) {
            records.add(new GroupMessageRecord(
                    results.getString("message_id"), results.getString("member_openid"),
                    results.getString("nickname"), results.getString("content"),
                    Instant.parse(results.getString("created_at")), results.getLong("id"),
                    results.getString("role")
            ));
        }
        return List.copyOf(records);
    }

    public String summary(String groupOpenid) {
        return database.read(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "SELECT summary FROM group_contexts WHERE group_openid = ?"
            )) {
                statement.setString(1, groupOpenid);
                try (ResultSet results = statement.executeQuery()) {
                    return results.next() ? results.getString(1) : "";
                }
            }
        });
    }

    public long contextGeneration(String groupOpenid) {
        return database.read(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "SELECT context_generation FROM group_contexts WHERE group_openid = ?"
            )) {
                statement.setString(1, groupOpenid);
                try (ResultSet results = statement.executeQuery()) {
                    return results.next() ? results.getLong(1) : 0;
                }
            }
        });
    }

    public boolean saveSummaryAndDelete(
            String groupOpenid,
            String summary,
            long expectedGeneration,
            long deleteThroughId,
            Instant updatedAt
    ) {
        return database.write(connection -> {
            long current = contextGeneration(connection, groupOpenid);
            if (current != expectedGeneration) {
                return false;
            }
            upsertSummary(connection, groupOpenid, summary, expectedGeneration, updatedAt);
            try (PreparedStatement statement = connection.prepareStatement(
                    "DELETE FROM group_messages WHERE group_openid = ? AND id <= ?"
            )) {
                statement.setString(1, groupOpenid);
                statement.setLong(2, deleteThroughId);
                statement.executeUpdate();
            }
            return true;
        });
    }

    public long resetContext(String groupOpenid, Instant updatedAt) {
        return database.write(connection -> {
            long generation = contextGeneration(connection, groupOpenid) + 1;
            boolean messageTableExists;
            try (PreparedStatement exists = connection.prepareStatement(
                    "SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = 'group_messages'"
            ); ResultSet tables = exists.executeQuery()) {
                messageTableExists = tables.next();
            }
            if (messageTableExists) {
                try (PreparedStatement statement = connection.prepareStatement(
                        "DELETE FROM group_messages WHERE group_openid = ?"
                )) {
                    statement.setString(1, groupOpenid);
                    statement.executeUpdate();
                }
            }
            upsertSummary(connection, groupOpenid, "", generation, updatedAt);
            return generation;
        });
    }

    private static long contextGeneration(Connection connection, String groupOpenid) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT context_generation FROM group_contexts WHERE group_openid = ?"
        )) {
            statement.setString(1, groupOpenid);
            try (ResultSet results = statement.executeQuery()) {
                return results.next() ? results.getLong(1) : 0;
            }
        }
    }

    private static void upsertSummary(
            Connection connection, String groupOpenid, String summary, long generation, Instant updatedAt
    ) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("""
                INSERT INTO group_contexts (group_openid, summary, updated_at, context_generation)
                VALUES (?, ?, ?, ?)
                ON CONFLICT (group_openid) DO UPDATE SET
                    summary = excluded.summary,
                    updated_at = excluded.updated_at,
                    context_generation = excluded.context_generation
                """)) {
            statement.setString(1, groupOpenid);
            statement.setString(2, summary);
            statement.setString(3, updatedAt.toString());
            statement.setLong(4, generation);
            statement.executeUpdate();
        }
    }

    public boolean messageTableExists() {
        return database.read(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = 'group_messages'"
            )) {
                try (ResultSet results = statement.executeQuery()) {
                    return results.next();
                }
            }
        });
    }

    private static void ensureColumn(Connection connection, String table, String column, String definition)
            throws SQLException {
        boolean exists = false;
        try (Statement statement = connection.createStatement();
             ResultSet results = statement.executeQuery("PRAGMA table_info(" + table + ")")) {
            while (results.next()) {
                if (column.equals(results.getString("name"))) {
                    exists = true;
                    break;
                }
            }
        }
        if (!exists) {
            try (Statement statement = connection.createStatement()) {
                statement.executeUpdate("ALTER TABLE " + table + " ADD COLUMN " + column + " " + definition);
            }
        }
    }
}
