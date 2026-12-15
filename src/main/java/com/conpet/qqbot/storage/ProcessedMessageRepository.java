package com.conpet.qqbot.storage;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.Duration;
import java.time.Instant;

public final class ProcessedMessageRepository {
    private static final Duration RETENTION = Duration.ofHours(2);
    private final BotDatabase database;

    public ProcessedMessageRepository(BotDatabase database) {
        this.database = database;
    }

    public boolean isProcessed(String messageId) {
        return database.read(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "SELECT 1 FROM processed_messages WHERE message_id = ?"
            )) {
                statement.setString(1, messageId);
                try (ResultSet results = statement.executeQuery()) {
                    return results.next();
                }
            }
        });
    }

    public void markProcessed(String messageId, Instant processedAt) {
        database.write(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "INSERT OR REPLACE INTO processed_messages (message_id, processed_at) VALUES (?, ?)"
            )) {
                statement.setString(1, messageId);
                statement.setString(2, processedAt.toString());
                statement.executeUpdate();
            }
            try (PreparedStatement statement = connection.prepareStatement(
                    "DELETE FROM processed_messages WHERE processed_at < ?"
            )) {
                statement.setString(1, processedAt.minus(RETENTION).toString());
                statement.executeUpdate();
            }
            return null;
        });
    }
}
