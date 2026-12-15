package com.conpet.qqbot.message;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GroupTaskExecutorTest {
    @Test
    void sameGroupIsSerialWhileDifferentGroupsCanRunInParallel() throws Exception {
        ThreadPoolExecutor pool = new ThreadPoolExecutor(
                2, 2, 0, TimeUnit.MILLISECONDS, new LinkedBlockingQueue<>()
        );
        GroupTaskExecutor executor = new GroupTaskExecutor(pool, 10, 5);
        CountDownLatch secondGroupStarted = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(3);
        List<String> order = new CopyOnWriteArrayList<>();

        executor.execute("group-a", () -> {
            try {
                assertTrue(secondGroupStarted.await(2, TimeUnit.SECONDS));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            order.add("A1");
            done.countDown();
        }, true);
        executor.execute("group-a", () -> {
            order.add("A2");
            done.countDown();
        }, true);
        executor.execute("group-b", () -> {
            order.add("B1");
            secondGroupStarted.countDown();
            done.countDown();
        }, true);

        assertTrue(done.await(3, TimeUnit.SECONDS));
        executor.close();
        assertTrue(order.indexOf("A1") < order.indexOf("A2"));
        assertEquals(3, order.size());
    }
}
