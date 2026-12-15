package com.conpet.qqbot.message;

import com.conpet.qqbot.config.RuntimeConfig;
import com.conpet.qqbot.model.GroupMessageEvent;
import org.apache.logging.log4j.CloseableThreadContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

public final class MessageProcessingPipeline implements AutoCloseable {
    private static final Logger log = LoggerFactory.getLogger(MessageProcessingPipeline.class);

    private final BotMessageHandler handler;
    private final ThreadPoolExecutor commandExecutor;
    private final GroupTaskExecutor groupExecutor;

    public MessageProcessingPipeline(BotMessageHandler handler, RuntimeConfig config) {
        this.handler = handler;
        this.commandExecutor = new ThreadPoolExecutor(
                config.commandThreads(), config.commandThreads(), 0, TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(config.queueCapacity()), new NamedThreads("command-")
        );
        ThreadPoolExecutor aiExecutor = new ThreadPoolExecutor(
                config.aiThreads(), config.aiThreads(), 0, TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(config.queueCapacity()), new NamedThreads("group-ai-")
        );
        this.groupExecutor = new GroupTaskExecutor(aiExecutor, config.queueCapacity(), config.perGroupAiQueue());
    }

    public void submit(GroupMessageEvent event) {
        String content = event.content() == null ? "" : event.content().strip();
        try {
            if (content.startsWith("/")) {
                commandExecutor.execute(trace(event, () -> handler.handle(event)));
            } else {
                groupExecutor.execute(event.groupOpenid(), trace(event, () -> handler.handle(event)), event.atMessage());
            }
        } catch (RejectedExecutionException e) {
            degrade(event);
        }
    }

    private void degrade(GroupMessageEvent event) {
        try {
            if (event.atMessage()) {
                commandExecutor.execute(trace(event, () -> handler.handleBusy(event)));
            } else {
                commandExecutor.execute(trace(event, () -> handler.recordOnly(event)));
            }
        } catch (RejectedExecutionException e) {
            log.warn("消息处理队列已满，丢弃事件 message={}", event.id());
        }
    }

    private static Runnable trace(GroupMessageEvent event, Runnable task) {
        return () -> {
            try (CloseableThreadContext.Instance ignored = CloseableThreadContext.put("traceId", UUID.randomUUID().toString())
                    .put("groupOpenid", event.groupOpenid())
                    .put("messageId", event.id())) {
                task.run();
            }
        };
    }

    public PipelineStats stats() {
        return new PipelineStats(commandExecutor.getQueue().size(), groupExecutor.queuedTasks(), groupExecutor.activeGroups());
    }

    @Override
    public void close() {
        groupExecutor.close();
        commandExecutor.shutdown();
        try {
            if (!commandExecutor.awaitTermination(5, TimeUnit.SECONDS)) {
                commandExecutor.shutdownNow();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            commandExecutor.shutdownNow();
        }
    }

    private static final class NamedThreads implements ThreadFactory {
        private final String prefix;
        private final AtomicInteger sequence = new AtomicInteger();

        private NamedThreads(String prefix) {
            this.prefix = prefix;
        }

        @Override
        public Thread newThread(Runnable runnable) {
            Thread thread = new Thread(runnable, prefix + sequence.incrementAndGet());
            thread.setDaemon(true);
            return thread;
        }
    }
}
