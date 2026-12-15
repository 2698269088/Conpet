package com.conpet.qqbot.command;

import com.conpet.qqbot.config.SecurityConfig;
import com.conpet.qqbot.model.GroupMessageEvent;

public final class PermissionService {
    private final SecurityConfig security;

    public PermissionService(SecurityConfig security) {
        this.security = security;
    }

    public boolean canManage(GroupMessageEvent event) {
        return security.botAdmins().contains(event.memberOpenid())
                || "owner".equals(event.memberRole())
                || "admin".equals(event.memberRole());
    }
}
