package com.conpet.qqbot.message;

import com.conpet.qqbot.model.GroupMessageEvent;

@FunctionalInterface
public interface GroupMessageSender {
    void reply(GroupMessageEvent event, String markdownBody);
}
