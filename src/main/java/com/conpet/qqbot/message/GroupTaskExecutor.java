package com.conpet.qqbot.message;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

public final class GroupTaskExecutor implements AutoCloseable {
    private static final Logger log = LoggerFactory.getLogger(GroupTaskExecutor.class);

    private final ThreadPoolExecutor executor;
    private final int capacity;
    private final int perGroupAiLimit;
    private final Object lock = new Object();
    private final Map<String, GroupQueue> groups = new HashMap<>();
    private int totalTasks;
    private boolean closed;

    public GroupTaskExecutor(ThreadPoolExecutor executor, int capacity, int perGroupAiLimit) {
        this.executor = executor;
        this.capacity = capacity;
        this.perGroupAiLimit = perGroupAiLimit;
    }

    public void execute(String group, Runnable task, boolean aiTask) {
        synchronized (lock) {
            if (closed || totalTasks >= capacity) {
                throw new RejectedExecutionException("群任务队列已满");
            }
            GroupQueue queue = groups.computeIfAbsent(group, ignored -> new GroupQueue());
            if (aiTask && queue.aiTasks >= perGroupAiLimit) {
                throw new RejectedExecutionException("该群 AI 任务过多");
            }
            queue.tasks.add(new Task(task, aiTask));
            if (aiTask) {
                queue.aiTasks++;
            }
            totalTasks++;
            if (!queue.running) {
                queue.running = true;
                try {
                    executor.execute(() -> drain(group, queue));
                } catch (RejectedExecutionException e) {
                    queue.running = false;
                    queue.tasks.removeLast();
                    if (aiTask) {
                        queue.aiTasks--;
                    }
                    totalTasks--;
                    groups.remove(group, queue);
                    throw e;
                }
            }
        }
    }

    private void drain(String group, GroupQueue queue) {
        while (true) {
            Task task;
            synchronized (lock) {
                task = queue.tasks.poll();
                if (task == null) {
                    queue.running = false;
                    groups.remove(group, queue);
                    return;
                }
                if (task.aiTask) {
                    queue.aiTasks--;
                }
                totalTasks--;
            }
            try {
                task.runnable.run();
            } catch (RuntimeException e) {
                log.error("群后台任务执行失败，group={}：{}", group, e.getMessage());
            }
        }
    }

    public int queuedTasks() {
        synchronized (lock) {
            return totalTasks;
        }
    }

    public int activeGroups() {
        synchronized (lock) {
            return groups.size();
        }
    }

    @Override
    public void close() {
        synchronized (lock) {
            closed = true;
        }
        executor.shutdown();
        try {
            if (!executor.awaitTermination(5, TimeUnit.SECONDS)) {
                executor.shutdownNow();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            executor.shutdownNow();
        }
    }

    private static final class GroupQueue {
        private final ArrayDeque<Task> tasks = new ArrayDeque<>();
        private boolean running;
        private int aiTasks;
    }

    private record Task(Runnable runnable, boolean aiTask) {
    }
}
