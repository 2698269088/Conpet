package com.conpet.qqbot.resilience;

import com.conpet.qqbot.qq.QqApiException;
import com.conpet.qqbot.search.SearchApiException;

import java.util.concurrent.Callable;

public final class ResilientExecutor {
    private final int retryAttempts;
    private final CircuitBreaker circuitBreaker;

    public ResilientExecutor(int retryAttempts, CircuitBreaker circuitBreaker) {
        this.retryAttempts = retryAttempts;
        this.circuitBreaker = circuitBreaker;
    }

    public <T> T execute(String key, Callable<T> action) {
        circuitBreaker.beforeRequest(key);
        RuntimeException last = null;
        for (int attempt = 0; attempt <= retryAttempts; attempt++) {
            try {
                T result = action.call();
                circuitBreaker.onSuccess(key);
                return result;
            } catch (Exception e) {
                RuntimeException runtime = e instanceof RuntimeException r ? r : new RuntimeException(e);
                last = runtime;
                if (!isRetryable(runtime) || attempt == retryAttempts) {
                    break;
                }
                sleep(500L << attempt);
            }
        }
        circuitBreaker.onFailure(key);
        throw last;
    }

    public String status(String key) {
        return circuitBreaker.status(key);
    }

    private static boolean isRetryable(RuntimeException error) {
        int status = -1;
        if (error instanceof QqApiException q) {
            status = q.httpStatus();
        } else if (error instanceof SearchApiException s) {
            status = s.httpStatus();
        }
        if (status == 408 || status == 429 || status >= 500) {
            return true;
        }
        if (status >= 400) {
            return false;
        }
        String message = error.getMessage() == null ? "" : error.getMessage().toLowerCase();
        return message.contains("网络") || message.contains("timeout") || message.contains("timed out")
                || message.contains("http 429") || message.contains("http 408") || message.contains("http 5");
    }

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis + (long) (Math.random() * 250));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException("重试等待被中断", e);
        }
    }
}
