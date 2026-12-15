package com.conpet.qqbot.message;

import com.conpet.qqbot.model.GroupMessageEvent;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

public final class SessionBootstrapBuffer {
    public static final int MAX_BUFFERED_MESSAGES = 30;

    private final Object lock = new Object();
    private final Map<String, GroupState> groups = new HashMap<>();
    private final Clock clock;
    private final Predicate<String> activatedLookup;

    public SessionBootstrapBuffer(Clock clock) {
        this(clock, group -> false);
    }

    public SessionBootstrapBuffer(Clock clock, Predicate<String> activatedLookup) {
        this.clock = clock;
        this.activatedLookup = activatedLookup;
    }

    public void initialize(String groupOpenid) {
        synchronized (lock) {
            state(groupOpenid);
        }
    }

    public void buffer(GroupMessageEvent event, String content) {
        synchronized (lock) {
            GroupState state = state(event.groupOpenid());
            if (!state.pending) {
                return;
            }
            state.messages.addLast(new BootstrapMessage(
                    event.id(),
                    event.memberOpenid(),
                    displayNickname(event.nickname()),
                    content,
                    clock.instant()
            ));
            while (state.messages.size() > MAX_BUFFERED_MESSAGES) {
                state.messages.removeFirst();
            }
        }
    }

    public List<BootstrapMessage> consume(GroupMessageEvent current, String currentContent) {
        synchronized (lock) {
            GroupState state = state(current.groupOpenid());
            if (!state.pending) {
                return List.of();
            }
            List<BootstrapMessage> messages = new ArrayList<>(state.messages);
            messages.add(new BootstrapMessage(
                    current.id(),
                    current.memberOpenid(),
                    displayNickname(current.nickname()),
                    currentContent,
                    clock.instant()
            ));
            state.pending = false;
            state.messages.clear();
            return List.copyOf(messages);
        }
    }

    public void reset(String groupOpenid) {
        synchronized (lock) {
            GroupState state = groups.computeIfAbsent(groupOpenid, ignored -> new GroupState(true));
            state.pending = true;
            state.messages.clear();
        }
    }

    public int bufferedCount(String groupOpenid) {
        synchronized (lock) {
            GroupState state = groups.get(groupOpenid);
            return state == null || !state.pending ? 0 : state.messages.size();
        }
    }

    public boolean isPending(String groupOpenid) {
        synchronized (lock) {
            GroupState state = groups.get(groupOpenid);
            return state == null ? !isActivated(groupOpenid) : state.pending;
        }
    }

    private GroupState state(String groupOpenid) {
        return groups.computeIfAbsent(groupOpenid, ignored -> new GroupState(!isActivated(groupOpenid)));
    }

    private boolean isActivated(String groupOpenid) {
        try {
            return activatedLookup.test(groupOpenid);
        } catch (RuntimeException e) {
            return false;
        }
    }

    private static String displayNickname(String nickname) {
        return nickname == null || nickname.isBlank() ? "群友" : nickname.strip();
    }

    private static final class GroupState {
        private boolean pending;
        private final ArrayDeque<BootstrapMessage> messages = new ArrayDeque<>();

        private GroupState(boolean pending) {
            this.pending = pending;
        }
    }

    public record BootstrapMessage(
            String messageId,
            String memberOpenid,
            String nickname,
            String content,
            Instant time
    ) {
    }
}
