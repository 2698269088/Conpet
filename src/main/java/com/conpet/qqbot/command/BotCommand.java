package com.conpet.qqbot.command;

import java.util.Optional;

public enum BotCommand {
    HELP("/帮助"),
    CHECK_IN("/签到"),
    LEADERBOARD("/签到榜"),
    LUCK("/今日人品"),
    IMAGE("/识图");

    private final String text;

    BotCommand(String text) {
        this.text = text;
    }

    public String text() {
        return text;
    }

    static Optional<BotCommand> resolve(String content) {
        for (BotCommand command : values()) {
            if (command.text.equals(content)) {
                return Optional.of(command);
            }
        }
        return Optional.empty();
    }
}
