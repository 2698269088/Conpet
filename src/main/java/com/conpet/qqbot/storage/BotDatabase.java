package com.conpet.qqbot.storage;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.concurrent.locks.ReentrantLock;

public final class BotDatabase implements AutoCloseable {
    @FunctionalInterface
    public interface SqlWork<T> {
        T run(Connection connection) throws SQLException;
    }

    private final String jdbcUrl;
    private final ReentrantLock writeLock = new ReentrantLock();

    public BotDatabase(Path databasePath) {
        try {
            Path absolute = databasePath.toAbsolutePath().normalize();
            Path parent = absolute.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            jdbcUrl = "jdbc:sqlite:" + absolute;
            write(connection -> {
                initialize(connection);
                return null;
            });
        } catch (Exception e) {
            throw new IllegalStateException("初始化 SQLite 数据库失败", e);
        }
    }

    private Connection open() throws SQLException {
        Connection connection = DriverManager.getConnection(jdbcUrl);
        try (Statement statement = connection.createStatement()) {
            statement.execute("PRAGMA foreign_keys = ON");
            statement.execute("PRAGMA busy_timeout = 5000");
            statement.execute("PRAGMA journal_mode = WAL");
        }
        return connection;
    }

    public <T> T read(SqlWork<T> work) {
        try (Connection connection = open()) {
            return work.run(connection);
        } catch (SQLException e) {
            throw new IllegalStateException("SQLite 读取失败", e);
        }
    }

    public <T> T write(SqlWork<T> work) {
        writeLock.lock();
        try (Connection connection = open()) {
            connection.setAutoCommit(false);
            try {
                T result = work.run(connection);
                connection.commit();
                return result;
            } catch (SQLException | RuntimeException e) {
                connection.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("SQLite 写入失败", e);
        } finally {
            writeLock.unlock();
        }
    }

    private static void initialize(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS group_members (
                        group_openid TEXT NOT NULL,
                        member_openid TEXT NOT NULL,
                        nickname TEXT NOT NULL,
                        updated_at TEXT NOT NULL,
                        PRIMARY KEY (group_openid, member_openid)
                    )
                    """);
            statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS check_ins (
                        group_openid TEXT NOT NULL,
                        member_openid TEXT NOT NULL,
                        check_in_date TEXT NOT NULL,
                        points INTEGER NOT NULL CHECK (points > 0),
                        checked_in_at TEXT NOT NULL,
                        PRIMARY KEY (group_openid, member_openid, check_in_date),
                        FOREIGN KEY (group_openid, member_openid)
                            REFERENCES group_members (group_openid, member_openid)
                    )
                    """);
            statement.executeUpdate("""
                    CREATE INDEX IF NOT EXISTS idx_check_ins_group_member
                    ON check_ins (group_openid, member_openid)
                    """);
            statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS processed_messages (
                        message_id TEXT PRIMARY KEY,
                        processed_at TEXT NOT NULL
                    )
                    """);
            statement.executeUpdate("""
                    CREATE INDEX IF NOT EXISTS idx_processed_messages_time
                    ON processed_messages (processed_at)
                    """);
        }
    }

    @Override
    public void close() {
        // 短连接由各个事务自行关闭。
    }
}
