package com.conpet.qqbot.qq;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReconnectBackoffTest {
    @Test
    void delayGrowsToCapAndResetsAfterReady() {
        ReconnectBackoff backoff = new ReconnectBackoff(1_000, 5_000);

        assertEquals(1_000, backoff.nextDelayMillis());
        assertEquals(2_000, backoff.nextDelayMillis());
        assertEquals(4_000, backoff.nextDelayMillis());
        assertEquals(5_000, backoff.nextDelayMillis());
        assertEquals(5_000, backoff.nextDelayMillis());

        backoff.reset();
        assertEquals(1_000, backoff.nextDelayMillis());
    }

    @Test
    void closeCodesDetermineResumeAndFatalBehavior() {
        assertTrue(QqGatewayClient.shouldResumeAfterClose(4008));
        assertTrue(QqGatewayClient.shouldResumeAfterClose(4009));
        assertFalse(QqGatewayClient.shouldResumeAfterClose(4006));
        assertTrue(QqGatewayClient.isFatalCloseCode(4914));
        assertTrue(QqGatewayClient.isFatalCloseCode(4915));
        assertFalse(QqGatewayClient.isFatalCloseCode(4009));
    }
}
