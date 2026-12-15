package com.conpet.qqbot.command;

import com.conpet.qqbot.model.GroupMessageEvent;

import java.util.function.Function;

public record CommandSpec(
        String name,
        String description,
        boolean adminOnly,
        boolean acceptsArguments,
        Function<GroupMessageEvent, String> action
) {
}
