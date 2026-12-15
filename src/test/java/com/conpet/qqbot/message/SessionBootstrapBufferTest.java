package com.conpet.qqbot.message;

import com.conpet.qqbot.model.GroupMessageEvent;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SessionBootstrapBufferTest {
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-15T00:00:00Z"), ZoneOffset.UTC);

    @Test
    void keepsLatestThirtyMessagesAddsCurrentThenClosesSession() {
        SessionBootstrapBuffer buffer = new SessionBootstrapBuffer(CLOCK);
        for (int i = 0; i < 35; i++) {
            buffer.buffer(event("plain-" + i, "group", false, "消息 " + i), "消息 " + i);
        }

        assertEquals(30, buffer.bufferedCount("group"));
        List<SessionBootstrapBuffer.BootstrapMessage> messages = buffer.consume(
                event("at", "group", true, "当前问题"), "当前问题"
        );

        assertEquals(31, messages.size());
        assertEquals("消息 5", messages.get(0).content());
        assertEquals("消息 34", messages.get(29).content());
        assertEquals("at", messages.get(30).messageId());
        assertEquals("当前问题", messages.get(30).content());
        assertFalse(buffer.isPending("group"));
        assertTrue(buffer.consume(event("at-2", "group", true, "后续"), "后续").isEmpty());

        buffer.reset("group");
        assertTrue(buffer.isPending("group"));
        assertEquals(0, buffer.bufferedCount("group"));
        buffer.buffer(event("after-reset", "group", false, "重置后"), "重置后");
        List<SessionBootstrapBuffer.BootstrapMessage> next = buffer.consume(
                event("at-3", "group", true, "新问题"), "新问题"
        );
        assertEquals(2, next.size());
        assertEquals("after-reset", next.get(0).messageId());
    }

    @Test
    void activatedGroupFromPreviousRunDoesNotStartBootstrapAfterRestart() {
        SessionBootstrapBuffer buffer = new SessionBootstrapBuffer(CLOCK, group -> Set.of("activated").contains(group));
        buffer.initialize("activated");
        buffer.initialize("fresh");

        buffer.buffer(event("old", "activated", false, "旧会话消息"), "旧会话消息");
        buffer.buffer(event("new", "fresh", false, "新群消息"), "新群消息");

        assertTrue(buffer.consume(event("at-old", "activated", true, "你好"), "你好").isEmpty());
        List<SessionBootstrapBuffer.BootstrapMessage> fresh = buffer.consume(
                event("at-new", "fresh", true, "你好"), "你好"
        );
        assertEquals(2, fresh.size());
        assertEquals("新群消息", fresh.get(0).content());
    }

    private static GroupMessageEvent event(String id, String group, boolean at, String content) {
        return new GroupMessageEvent(id, group, "member", "成员", content, at);
    }
}
