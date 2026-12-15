package com.conpet.qqbot.command;

import com.conpet.qqbot.config.BotConfig;
import com.conpet.qqbot.config.SecurityConfig;
import com.conpet.qqbot.image.ImageRecognitionException;
import com.conpet.qqbot.image.ImageRecognitionService;
import com.conpet.qqbot.model.GroupMessageEvent;
import com.conpet.qqbot.model.MessageAttachment;
import com.conpet.qqbot.storage.CheckInResult;
import com.conpet.qqbot.storage.LeaderboardEntry;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

public final class CommandDispatcher {
    private final CheckInService checkInService;
    private final LuckService luckService;
    private final ImageRecognitionService imageRecognitionService;
    private final PermissionService permissionService;
    private final Function<String, Boolean> thinkingResolver;
    private final String botName;
    private final Map<String, CommandSpec> commands = new LinkedHashMap<>();

    public CommandDispatcher(CheckInService checkInService, LuckService luckService) {
        this(checkInService, luckService, ImageRecognitionService.disabled("图片识别功能尚未配置。"));
    }

    public CommandDispatcher(
            CheckInService checkInService,
            LuckService luckService,
            ImageRecognitionService imageRecognitionService
    ) {
        this(
                checkInService, luckService, imageRecognitionService,
                new PermissionService(SecurityConfig.defaults()), List.of(), null, BotConfig.DEFAULT_BOT_NAME
        );
    }

    public CommandDispatcher(
            CheckInService checkInService,
            LuckService luckService,
            ImageRecognitionService imageRecognitionService,
            PermissionService permissionService,
            List<CommandSpec> additionalCommands
    ) {
        this(
                checkInService, luckService, imageRecognitionService,
                permissionService, additionalCommands, null, BotConfig.DEFAULT_BOT_NAME
        );
    }

    public CommandDispatcher(
            CheckInService checkInService,
            LuckService luckService,
            ImageRecognitionService imageRecognitionService,
            PermissionService permissionService,
            List<CommandSpec> additionalCommands,
            Function<String, Boolean> thinkingResolver
    ) {
        this(
                checkInService, luckService, imageRecognitionService,
                permissionService, additionalCommands, thinkingResolver, BotConfig.DEFAULT_BOT_NAME
        );
    }

    public CommandDispatcher(
            CheckInService checkInService,
            LuckService luckService,
            ImageRecognitionService imageRecognitionService,
            PermissionService permissionService,
            List<CommandSpec> additionalCommands,
            Function<String, Boolean> thinkingResolver,
            String botName
    ) {
        this.checkInService = checkInService;
        this.luckService = luckService;
        this.imageRecognitionService = imageRecognitionService;
        this.permissionService = permissionService;
        this.thinkingResolver = thinkingResolver;
        this.botName = botName;
        registerDefaults();
        additionalCommands.forEach(command -> commands.put(command.name(), command));
    }

    private void registerDefaults() {
        commands.put("/帮助", new CommandSpec("/帮助", "查看本帮助", false, false, event -> help()));
        commands.put("/签到", new CommandSpec("/签到", "每天签到一次，获得10积分", false, false, this::checkIn));
        commands.put("/签到榜", new CommandSpec("/签到榜", "查看本群累计积分前10名", false, false,
                event -> leaderboard(event.groupOpenid())));
        commands.put("/今日人品", new CommandSpec("/今日人品", "查看今日固定人品分数", false, false, this::luck));
        commands.put("/识图", new CommandSpec("/识图", "识别图片内容或文字", false, true, this::recognizeImage));
    }

    public Optional<String> dispatch(GroupMessageEvent event) {
        String content = event.content() == null ? "" : event.content().strip();
        if (!content.startsWith("/")) {
            return Optional.empty();
        }
        CommandSpec command = commands.get(content);
        if (command == null) {
            for (CommandSpec candidate : commands.values()) {
                if (candidate.acceptsArguments()
                        && (content.equals(candidate.name()) || content.startsWith(candidate.name() + " "))) {
                    command = candidate;
                    break;
                }
            }
        }
        if (command == null) {
            return Optional.of("没有识别这条指令，请使用 `/帮助` 查看可用功能。");
        }
        if (command.adminOnly() && !permissionService.canManage(event)) {
            return Optional.of("没有权限执行这条管理指令。");
        }
        return Optional.of(command.action().apply(event));
    }

    public List<CommandPanelItem> panelItems() {
        List<CommandPanelItem> items = new ArrayList<>();
        for (CommandSpec command : commands.values()) {
            items.add(new CommandPanelItem(command.name(), command.description(), command.adminOnly()));
        }
        return List.copyOf(items);
    }

    private String help() {
        StringBuilder help = new StringBuilder("**可用功能**\n- @" + botName + " + 非斜杠内容：结合群消息与 AI 对话");
        for (CommandSpec command : commands.values()) {
            help.append("\n- `").append(command.name()).append("`：").append(command.description());
            if (command.adminOnly()) {
                help.append("（管理指令）");
            }
        }
        return help.toString();
    }

    private String checkIn(GroupMessageEvent event) {
        CheckInResult result = checkInService.checkIn(event);
        String title = result.firstCheckInToday() ? "签到成功！获得 **10** 积分。" : "今天已经签到过啦，明天再来吧！";
        return title + "\n累计积分：**" + result.totalPoints() + "**，累计签到：**" + result.totalDays() + "** 天。";
    }

    private String leaderboard(String groupOpenid) {
        List<LeaderboardEntry> entries = checkInService.leaderboard(groupOpenid);
        if (entries.isEmpty()) {
            return "本群还没有签到记录，快来使用 `/签到` 拿下第一名吧！";
        }
        StringBuilder response = new StringBuilder("**本群签到榜（累计积分）**");
        for (int i = 0; i < entries.size(); i++) {
            LeaderboardEntry entry = entries.get(i);
            response.append('\n').append(i + 1).append(". ")
                    .append(TextFormatter.escapeMarkdown(entry.nickname()))
                    .append(" — ").append(entry.totalPoints()).append(" 分 / ")
                    .append(entry.totalDays()).append(" 天");
        }
        return response.toString();
    }

    private String luck(GroupMessageEvent event) {
        LuckResult result = luckService.today(event.groupOpenid(), event.memberOpenid());
        return "今日人品：**" + result.score() + " 分**\n评语：" + result.comment();
    }

    private String recognizeImage(GroupMessageEvent event) {
        List<MessageAttachment> images = event.allImages();
        if (images.isEmpty()) {
            return "请发送 `/识图` 并同时附上图片，或直接 @" + botName + " 发图片。";
        }
        try {
            String prompt = imagePrompt(event);
            if (thinkingResolver != null) {
                return imageRecognitionService.recognize(
                        prompt, images, thinkingResolver.apply(event.groupOpenid())
                );
            }
            return imageRecognitionService.recognize(prompt, images);
        } catch (ImageRecognitionException e) {
            return "图片识别失败：" + e.getMessage();
        } catch (RuntimeException e) {
            return "图片识别失败，请稍后重试。";
        }
    }

    private static String imagePrompt(GroupMessageEvent event) {
        String content = event.content();
        String prompt = content == null ? "" : content.strip();
        if (prompt.startsWith("/识图")) {
            prompt = prompt.substring(3).strip();
        }
        String referencedText = event.referencedText();
        if (referencedText.isBlank()) {
            return prompt;
        }
        if (referencedText.length() > 4000) {
            referencedText = referencedText.substring(0, 4000) + "\n（引用文字过长，已截断）";
        }
        String question = prompt.isBlank() ? "请分析被回复的图片和文字。" : prompt;
        return question + "\n\n被回复消息的文字：\n" + referencedText;
    }
}
