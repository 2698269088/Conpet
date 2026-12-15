package com.conpet.qqbot.message;

import com.conpet.qqbot.resilience.ResilientExecutor;
import com.conpet.qqbot.storage.GroupMessageRepository;

import java.time.Duration;
import java.time.Instant;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

public final class AdminCommandService {
    private final GroupMessageRepository repository;
    private final GroupChatService groupChat;
    private final Supplier<PipelineStats> pipelineStats;
    private final BooleanSupplier webSocketConnected;
    private final ResilientExecutor resilient;
    private final boolean defaultThinkingEnabled;
    private final SessionBootstrapBuffer bootstrapBuffer;
    private final Instant startedAt = Instant.now();

    public AdminCommandService(
            GroupMessageRepository repository,
            GroupChatService groupChat,
            Supplier<PipelineStats> pipelineStats,
            BooleanSupplier webSocketConnected,
            ResilientExecutor resilient
    ) {
        this(repository, groupChat, pipelineStats, webSocketConnected, resilient, false, null);
    }

    public AdminCommandService(
            GroupMessageRepository repository,
            GroupChatService groupChat,
            Supplier<PipelineStats> pipelineStats,
            BooleanSupplier webSocketConnected,
            ResilientExecutor resilient,
            boolean defaultThinkingEnabled
    ) {
        this(repository, groupChat, pipelineStats, webSocketConnected, resilient, defaultThinkingEnabled, null);
    }

    public AdminCommandService(
            GroupMessageRepository repository,
            GroupChatService groupChat,
            Supplier<PipelineStats> pipelineStats,
            BooleanSupplier webSocketConnected,
            ResilientExecutor resilient,
            boolean defaultThinkingEnabled,
            SessionBootstrapBuffer bootstrapBuffer
    ) {
        this.repository = repository;
        this.groupChat = groupChat;
        this.pipelineStats = pipelineStats;
        this.webSocketConnected = webSocketConnected;
        this.resilient = resilient;
        this.defaultThinkingEnabled = defaultThinkingEnabled;
        this.bootstrapBuffer = bootstrapBuffer;
    }

    public String thinking(String groupOpenid, String argument) {
        String value = argument == null ? "" : argument.strip().toLowerCase(java.util.Locale.ROOT);
        if (value.isBlank()) {
            return "当前群深度思考：**" + (groupChat.thinkingEnabled(groupOpenid) ? "开启" : "关闭")
                    + "**。使用 `/深度思考 on`、`/深度思考 off` 或 `/深度思考 default` 切换。";
        }
        if ("on".equals(value)) {
            repository.setThinkingOverride(groupOpenid, true);
            return "已开启当前群深度思考。";
        }
        if ("off".equals(value)) {
            repository.setThinkingOverride(groupOpenid, false);
            return "已关闭当前群深度思考。";
        }
        if ("default".equals(value)) {
            repository.setThinkingOverride(groupOpenid, null);
            return "已恢复当前群默认设置：深度思考**" + (defaultThinkingEnabled ? "开启" : "关闭") + "**。";
        }
        return "参数无效，请使用 `/深度思考 on`、`/深度思考 off` 或 `/深度思考 default`。";
    }

    public String reset(String groupOpenid) {
        long generation = groupChat.reset(groupOpenid);
        if (bootstrapBuffer != null) {
            bootstrapBuffer.reset(groupOpenid);
        }
        return "当前群上下文已重置，新会话已启动，会话版本：" + generation
                + "。最近 30 条普通消息将在下次 @BOT 时打包作为上下文。签到数据未受影响。";
    }

    public String stop(String groupOpenid) {
        repository.setRecordingEnabled(groupOpenid, false);
        return "已暂停当前群的新消息记录，已有上下文保留。";
    }

    public String resume(String groupOpenid) {
        repository.setRecordingEnabled(groupOpenid, true);
        return "已恢复当前群的消息记录。";
    }

    public String status(String groupOpenid) {
        PipelineStats stats = pipelineStats.get();
        long uptime = Duration.between(startedAt, Instant.now()).toSeconds();
        return "**运行状态**\n运行时长：" + uptime + " 秒"
                + "\nWebSocket：" + (webSocketConnected.getAsBoolean() ? "已连接" : "未连接")
                + "\n指令队列：" + stats.commandQueued() + "，AI 队列：" + stats.aiQueued()
                + "\n活跃任务群：" + stats.activeGroups()
                + "\n模型熔断：" + resilient.status("model")
                + "\n本群原始消息：" + repository.count(groupOpenid)
                + "\n本群摘要：" + (repository.summary(groupOpenid).isBlank() ? "无" : "有")
                + "\n消息记录：" + (repository.isRecordingEnabled(groupOpenid) ? "开启" : "暂停")
                + "\n深度思考：" + (groupChat.thinkingEnabled(groupOpenid) ? "开启" : "关闭");
    }
}
