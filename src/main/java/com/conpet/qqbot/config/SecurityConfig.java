package com.conpet.qqbot.config;

import java.util.Set;

public record SecurityConfig(Set<String> botAdmins) {
    public SecurityConfig {
        botAdmins = Set.copyOf(botAdmins);
    }

    public static SecurityConfig defaults() {
        return new SecurityConfig(Set.of());
    }
}
