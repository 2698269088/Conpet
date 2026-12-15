package com.conpet.qqbot.command;

import com.conpet.qqbot.config.SecurityConfig;
import com.conpet.qqbot.image.ImageRecognitionService;
import com.conpet.qqbot.model.GroupMessageEvent;
import com.conpet.qqbot.storage.BotDatabase;
import com.conpet.qqbot.storage.CheckInRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CommandDispatcherTest {
    @TempDir
    Path tempDir;
    private BotDatabase database;
    private CommandDispatcher dispatcher;

    @BeforeEach
    void setUp() {
        database = new BotDatabase(tempDir.resolve("dispatcher.db"));
        Clock clock = Clock.fixed(Instant.parse("2026-12-14T16:00:00Z"), CheckInService.BUSINESS_ZONE);
        CheckInService checkInService = new CheckInService(new CheckInRepository(database), clock);
        dispatcher = new CommandDispatcher(checkInService, new LuckService(clock));
    }

    @AfterEach
    void tearDown() {
        database.close();
    }

    @Test
    void nonSlashMessagesAreNeverDispatchedAsCommands() {
        for (String text : new String[]{"你好", "帮助", "签到", "签到榜", "今日人品", "识图", "普通聊天"}) {
            assertEquals(Optional.empty(), dispatcher.dispatch(event(text, true)));
            assertEquals(Optional.empty(), dispatcher.dispatch(event(text, false)));
        }
    }

    @Test
    void helpListsSlashCommandsAndAiUsage() {
        String help = dispatcher.dispatch(event("/帮助", false)).orElseThrow();
        assertTrue(help.contains("/签到"));
        assertTrue(help.contains("/签到榜"));
        assertTrue(help.contains("/今日人品"));
        assertTrue(help.contains("非斜杠内容"));
    }

    @Test
    void helpAndImageHintUseConfiguredBotName() {
        Clock clock = Clock.fixed(Instant.parse("2026-12-14T16:00:00Z"), CheckInService.BUSINESS_ZONE);
        CommandDispatcher named = new CommandDispatcher(
                new CheckInService(new CheckInRepository(database), clock), new LuckService(clock),
                ImageRecognitionService.disabled("未配置"), new PermissionService(SecurityConfig.defaults()),
                List.of(), null, "小助手"
        );

        String help = named.dispatch(event("/帮助", false)).orElseThrow();
        assertTrue(help.contains("@小助手 + 非斜杠内容"));
        String imageHint = named.dispatch(event("/识图", false)).orElseThrow();
        assertTrue(imageHint.contains("@小助手 发图片"));
    }

    @Test
    void repeatedCheckInAndLuckAreStable() {
        String first = dispatcher.dispatch(event("/签到", true)).orElseThrow();
        String duplicate = dispatcher.dispatch(event("/签到", true)).orElseThrow();
        String luck = dispatcher.dispatch(event("/今日人品", false)).orElseThrow();

        assertTrue(first.contains("获得 **10** 积分"));
        assertTrue(duplicate.contains("已经签到"));
        assertTrue(duplicate.contains("累计积分：**10**"));
        assertEquals(luck, dispatcher.dispatch(event("/今日人品", true)).orElseThrow());
    }

    @Test
    void leaderboardEscapesNicknamesAndUnknownSlashHasFallback() {
        GroupMessageEvent checkIn = new GroupMessageEvent(
                "message-1", "group-a", "member-a", "*小明*_<x>", "/签到", true
        );
        dispatcher.dispatch(checkIn);
        String leaderboard = dispatcher.dispatch(event("/签到榜", false)).orElseThrow();

        assertTrue(leaderboard.contains("\\*小明\\*\\_\\<x\\>"));
        assertTrue(leaderboard.contains("10 分 / 1 天"));
        assertTrue(dispatcher.dispatch(event("/不存在", false)).orElseThrow().contains("/帮助"));
        assertEquals(Optional.empty(), dispatcher.dispatch(event("普通聊天", false)));
    }

    private static GroupMessageEvent event(String content, boolean atMessage) {
        return new GroupMessageEvent("message-id", "group-a", "member-a", "测试成员", content, atMessage);
    }
}
