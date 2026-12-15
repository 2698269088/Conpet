package com.conpet.qqbot.message;

import com.conpet.qqbot.command.CommandDispatcher;
import com.conpet.qqbot.config.RuntimeConfig;
import com.conpet.qqbot.resilience.TokenBucketRateLimiter;
import com.conpet.qqbot.model.GroupMessageEvent;
import com.conpet.qqbot.storage.GroupMessageRecord;
import com.conpet.qqbot.storage.GroupMessageRepository;
import com.conpet.qqbot.storage.ProcessedMessageRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

public final class BotMessageHandler {
    private static final Logger log = LoggerFactory.getLogger(BotMessageHandler.class);

    private final CommandDispatcher dispatcher;
    private final ProcessedMessageRepository processedMessages;
    private final GroupMessageRepository groupMessages;
    private final MessageContentService messageContent;
    private final GroupChatService groupChat;
    private final GroupMessageSender sender;
    private final Clock clock;
    private final TokenBucketRateLimiter rateLimiter;
    private final RuntimeConfig runtimeConfig;
    private final SessionBootstrapBuffer bootstrapBuffer;

    public BotMessageHandler(
            CommandDispatcher dispatcher,
            ProcessedMessageRepository processedMessages,
            GroupMessageRepository groupMessages,
            MessageContentService messageContent,
            GroupChatService groupChat,
            GroupMessageSender sender,
            Clock clock
    ) {
        this(
                dispatcher, processedMessages, groupMessages, messageContent, groupChat, sender, clock,
                new TokenBucketRateLimiter(), RuntimeConfig.defaults(),
                new SessionBootstrapBuffer(clock, groupMessages::isActivated)
        );
    }

    public BotMessageHandler(
            CommandDispatcher dispatcher,
            ProcessedMessageRepository processedMessages,
            GroupMessageRepository groupMessages,
            MessageContentService messageContent,
            GroupChatService groupChat,
            GroupMessageSender sender,
            Clock clock,
            TokenBucketRateLimiter rateLimiter,
            RuntimeConfig runtimeConfig
    ) {
        this(
                dispatcher, processedMessages, groupMessages, messageContent, groupChat, sender, clock,
                rateLimiter, runtimeConfig, new SessionBootstrapBuffer(clock, groupMessages::isActivated)
        );
    }

    public BotMessageHandler(
            CommandDispatcher dispatcher,
            ProcessedMessageRepository processedMessages,
            GroupMessageRepository groupMessages,
            MessageContentService messageContent,
            GroupChatService groupChat,
            GroupMessageSender sender,
            Clock clock,
            TokenBucketRateLimiter rateLimiter,
            RuntimeConfig runtimeConfig,
            SessionBootstrapBuffer bootstrapBuffer
    ) {
        this.dispatcher = dispatcher;
        this.processedMessages = processedMessages;
        this.groupMessages = groupMessages;
        this.messageContent = messageContent;
        this.groupChat = groupChat;
        this.sender = sender;
        this.clock = clock;
        this.rateLimiter = rateLimiter;
        this.runtimeConfig = runtimeConfig;
        this.bootstrapBuffer = bootstrapBuffer;
    }

    public void handle(GroupMessageEvent event) {
        if (processedMessages.isProcessed(event.id())) {
            return;
        }
        bootstrapBuffer.initialize(event.groupOpenid());
        recordIfActivated(event);
        String content = event.content() == null ? "" : event.content().strip();
        bufferOrdinaryMessage(event, content);

        Optional<String> response;
        GroupChatService.ChatAnswer aiAnswer = null;
        if (content.startsWith("/")) {
            response = dispatcher.dispatch(event);
        } else if (event.atMessage()) {
            if (!allowAi(event)) {
                response = Optional.of("AI 请求过于频繁，请稍后再试。");
            } else {
                aiAnswer = answerWithAi(event);
                response = Optional.of(aiAnswer.text());
            }
        } else {
            response = Optional.empty();
        }

        GroupChatService.ChatAnswer finalAiAnswer = aiAnswer;
        boolean aiCommand = usesArgument(content, "/搜索") || usesArgument(content, "/解析")
                || usesArgument(content, "/识图");
        long commandGeneration = aiCommand ? groupMessages.contextGeneration(event.groupOpenid()) : 0;
        response.ifPresent(body -> {
            sender.reply(event, body);
            if (finalAiAnswer != null && finalAiAnswer.success()) {
                groupChat.recordAssistant(event, body, finalAiAnswer.generation());
            } else if (aiCommand && !body.startsWith("网页解析失败：")) {
                groupChat.recordAssistant(event, body, commandGeneration);
            }
        });
        processedMessages.markProcessed(event.id(), clock.instant());
    }

    private static boolean usesArgument(String content, String command) {
        return content.equals(command) || content.startsWith(command + " ");
    }

    public void recordOnly(GroupMessageEvent event) {
        if (processedMessages.isProcessed(event.id())) {
            return;
        }
        recordIfActivated(event);
        String content = event.content() == null ? "" : event.content().strip();
        bufferOrdinaryMessage(event, content);
        processedMessages.markProcessed(event.id(), clock.instant());
    }

    public void handleBusy(GroupMessageEvent event) {
        if (processedMessages.isProcessed(event.id())) {
            return;
        }
        sender.reply(event, "当前消息较多，请稍后重试。");
        processedMessages.markProcessed(event.id(), clock.instant());
    }

    private boolean allowAi(GroupMessageEvent event) {
        return rateLimiter.tryAcquire("ai:member:" + event.groupOpenid() + ":" + event.memberOpenid(),
                runtimeConfig.aiMemberPerMinute())
                && rateLimiter.tryAcquire("ai:group:" + event.groupOpenid(), runtimeConfig.aiGroupPerMinute());
    }

    private void recordIfActivated(GroupMessageEvent event) {
        try {
            Instant now = clock.instant();
            boolean activated = groupMessages.isActivated(event.groupOpenid());
            if (!activated && event.atMessage()) {
                groupMessages.activate(event.groupOpenid(), event.memberOpenid(), now);
                activated = true;
            }
            if (activated && groupMessages.isRecordingEnabled(event.groupOpenid())) {
                groupChat.record(new GroupMessageRecord(
                        event.id(),
                        event.memberOpenid(),
                        event.nickname(),
                        messageContent.toStoredText(event),
                        now
                ), event.groupOpenid());
            }
        } catch (RuntimeException e) {
            log.error("记录群消息失败，group={}，message={}：{}",
                    event.groupOpenid(), event.id(), e.getMessage());
        }
    }

    private void bufferOrdinaryMessage(GroupMessageEvent event, String content) {
        if (content.startsWith("/") || event.atMessage()) {
            return;
        }
        try {
            bootstrapBuffer.buffer(event, messageContent.toBufferedText(event));
        } catch (RuntimeException e) {
            log.warn("暂存新会话消息失败，group={}，message={}：{}",
                    event.groupOpenid(), event.id(), e.getMessage());
        }
    }

    private GroupChatService.ChatAnswer answerWithAi(GroupMessageEvent event) {
        try {
            List<SessionBootstrapBuffer.BootstrapMessage> bootstrapMessages =
                    bootstrapBuffer.consume(event, messageContent.toStoredText(event));
            return groupChat.answerWithGeneration(event, bootstrapMessages);
        } catch (RuntimeException e) {
            log.error("AI 处理群消息失败，group={}，message={}：{}",
                    event.groupOpenid(), event.id(), e.getMessage());
            return new GroupChatService.ChatAnswer(
                    "AI 回复失败，请稍后重试。", groupMessages.contextGeneration(event.groupOpenid()), false
            );
        }
    }
}
