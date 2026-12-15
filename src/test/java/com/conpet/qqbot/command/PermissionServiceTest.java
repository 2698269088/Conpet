package com.conpet.qqbot.command;

import com.conpet.qqbot.config.SecurityConfig;
import com.conpet.qqbot.model.GroupMessageEvent;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PermissionServiceTest {
    @Test
    void groupManagersAndBotAdminsCanManageButMembersCannot() {
        PermissionService service = new PermissionService(new SecurityConfig(Set.of("bot-admin")));
        assertTrue(service.canManage(event("owner-user", "owner")));
        assertTrue(service.canManage(event("group-admin", "admin")));
        assertTrue(service.canManage(event("bot-admin", "member")));
        assertFalse(service.canManage(event("member", "member")));
    }

    private static GroupMessageEvent event(String member, String role) {
        return new GroupMessageEvent(
                "id", "group", member, "成员", "/状态", true,
                List.of(), 0, "", List.of(), role
        );
    }
}
