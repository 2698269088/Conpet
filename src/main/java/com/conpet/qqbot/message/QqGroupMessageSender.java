package com.conpet.qqbot.message;

import com.conpet.qqbot.command.TextFormatter;
import com.conpet.qqbot.config.RuntimeConfig;
import com.conpet.qqbot.resilience.ResilientExecutor;
import com.conpet.qqbot.resilience.TokenBucketRateLimiter;
import com.conpet.qqbot.model.GroupMessageEvent;
import com.conpet.qqbot.qq.QqApiClient;

public final class QqGroupMessageSender implements GroupMessageSender {
    private final QqApiClient apiClient;
    private TokenBucketRateLimiter rateLimiter;
    private RuntimeConfig runtimeConfig = RuntimeConfig.defaults();
    private ResilientExecutor resilient;

    public QqGroupMessageSender(QqApiClient apiClient) {
        this.apiClient = apiClient;
    }

    public QqGroupMessageSender(
            QqApiClient apiClient,
            TokenBucketRateLimiter rateLimiter,
            RuntimeConfig runtimeConfig,
            ResilientExecutor resilient
    ) {
        this.apiClient = apiClient;
        this.rateLimiter = rateLimiter;
        this.runtimeConfig = runtimeConfig;
        this.resilient = resilient;
    }

    @Override
    public void reply(GroupMessageEvent event, String markdownBody) {
        String mention = "<qqbot-at-user id=\""
                + TextFormatter.escapeXmlAttribute(event.memberOpenid())
                + "\" /> ";
        if (rateLimiter != null && (!rateLimiter.tryAcquire("qq:global", runtimeConfig.qqGlobalPerMinute())
                || !rateLimiter.tryAcquire("qq:group:" + event.groupOpenid(), runtimeConfig.qqGroupPerMinute()))) {
            throw new IllegalStateException("QQ 消息发送过于频繁");
        }
        if (resilient == null) {
            apiClient.postGroupMarkdown(event.groupOpenid(), event.id(), mention + markdownBody);
        } else {
            resilient.execute("qq", () -> {
                apiClient.postGroupMarkdown(event.groupOpenid(), event.id(), mention + markdownBody);
                return null;
            });
        }
    }
}
