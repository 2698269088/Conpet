package com.conpet.qqbot;

import com.conpet.qqbot.command.CheckInService;
import com.conpet.qqbot.command.CommandDispatcher;
import com.conpet.qqbot.command.CommandSpec;
import com.conpet.qqbot.command.LuckService;
import com.conpet.qqbot.command.PermissionService;
import com.conpet.qqbot.config.BotConfig;
import com.conpet.qqbot.config.RuntimeConfig;
import com.conpet.qqbot.image.ChatModelClient;
import com.conpet.qqbot.image.ChatModelFactory;
import com.conpet.qqbot.image.ImageRecognitionFactory;
import com.conpet.qqbot.image.ImageRecognitionService;
import com.conpet.qqbot.image.OpenAiToolCallingClient;
import com.conpet.qqbot.message.AdminCommandService;
import com.conpet.qqbot.message.BotMessageHandler;
import com.conpet.qqbot.message.GroupChatService;
import com.conpet.qqbot.message.MessageContentService;
import com.conpet.qqbot.message.MessageProcessingPipeline;
import com.conpet.qqbot.message.QqGroupMessageSender;
import com.conpet.qqbot.message.SessionBootstrapBuffer;
import com.conpet.qqbot.message.ToolCallingService;
import com.conpet.qqbot.panel.CommandPanelService;
import com.conpet.qqbot.qq.AccessTokenProvider;
import com.conpet.qqbot.qq.QqApiClient;
import com.conpet.qqbot.qq.QqGatewayClient;
import com.conpet.qqbot.resilience.CircuitBreaker;
import com.conpet.qqbot.resilience.ResilientExecutor;
import com.conpet.qqbot.resilience.TokenBucketRateLimiter;
import com.conpet.qqbot.search.SearchToolService;
import com.conpet.qqbot.storage.BotDatabase;
import com.conpet.qqbot.storage.CheckInRepository;
import com.conpet.qqbot.storage.GroupMessageRepository;
import com.conpet.qqbot.storage.ProcessedMessageRepository;
import com.conpet.qqbot.web.JsoupWebPageParser;
import com.conpet.qqbot.web.WebPageToolService;
import com.fasterxml.jackson.databind.ObjectMapper;
import okhttp3.OkHttpClient;
import org.apache.logging.log4j.LogManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Clock;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

public final class ConpetBotApplication {
    private static final Logger log = LoggerFactory.getLogger(ConpetBotApplication.class);

    private ConpetBotApplication() {
    }

    public static void main(String[] args) throws InterruptedException {
        BotConfig config = BotConfig.load();
        RuntimeConfig runtime = config.runtime();
        ObjectMapper objectMapper = new ObjectMapper();
        OkHttpClient qqHttp = new OkHttpClient.Builder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .writeTimeout(runtime.qqTimeoutSeconds(), TimeUnit.SECONDS)
                .readTimeout(runtime.qqTimeoutSeconds(), TimeUnit.SECONDS)
                .callTimeout(runtime.qqTimeoutSeconds(), TimeUnit.SECONDS)
                .build();
        OkHttpClient webSocketHttp = qqHttp.newBuilder()
                .readTimeout(0, TimeUnit.MILLISECONDS)
                .callTimeout(0, TimeUnit.MILLISECONDS)
                .build();
        OkHttpClient modelHttp = qqHttp.newBuilder()
                .writeTimeout(runtime.modelTimeoutSeconds(), TimeUnit.SECONDS)
                .readTimeout(runtime.modelTimeoutSeconds(), TimeUnit.SECONDS)
                .callTimeout(runtime.modelTimeoutSeconds(), TimeUnit.SECONDS)
                .build();
        OkHttpClient searchHttp = qqHttp.newBuilder()
                .writeTimeout(runtime.searchTimeoutSeconds(), TimeUnit.SECONDS)
                .readTimeout(runtime.searchTimeoutSeconds(), TimeUnit.SECONDS)
                .callTimeout(runtime.searchTimeoutSeconds(), TimeUnit.SECONDS)
                .build();

        CircuitBreaker circuitBreaker = new CircuitBreaker(
                runtime.circuitFailureThreshold(), runtime.circuitOpenSeconds(), Clock.systemUTC()
        );
        ResilientExecutor resilient = new ResilientExecutor(runtime.retryAttempts(), circuitBreaker);
        TokenBucketRateLimiter rateLimiter = new TokenBucketRateLimiter();
        Clock businessClock = CheckInService.systemClock();
        AccessTokenProvider tokenProvider = new AccessTokenProvider(qqHttp, objectMapper, config, Clock.systemUTC());
        QqApiClient apiClient = new QqApiClient(qqHttp, objectMapper, config, tokenProvider);
        BotDatabase database = new BotDatabase(config.databasePath());
        CheckInService checkInService = new CheckInService(new CheckInRepository(database), businessClock);
        LuckService luckService = new LuckService(businessClock);
        ImageRecognitionService imageRecognitionService = ImageRecognitionFactory.create(
                config, modelHttp, objectMapper
        );
        ChatModelClient chatModelClient = ChatModelFactory.create(config, modelHttp, objectMapper);
        GroupMessageRepository groupMessages = new GroupMessageRepository(database);
        SearchToolService searchToolService = new SearchToolService(
                config, searchHttp, objectMapper, resilient, rateLimiter
        );
        WebPageToolService webPageToolService = new WebPageToolService(
                new JsoupWebPageParser(searchHttp), objectMapper, rateLimiter, runtime
        );
        ToolCallingService toolCallingService = null;
        if (!config.image().modelApiKey().isBlank()) {
            toolCallingService = new ToolCallingService(
                    new OpenAiToolCallingClient(
                            modelHttp, objectMapper, config.image().modelApiKey(),
                            config.image().modelBaseUrl(), config.image().modelName(), resilient,
                            config.image().thinkingEnabled(), config.image().thinkingFormat()
                    ), searchToolService, chatModelClient, objectMapper, webPageToolService
            );
        }
        GroupChatService groupChat = new GroupChatService(
                groupMessages, chatModelClient, imageRecognitionService, objectMapper, toolCallingService,
                config.image().thinkingEnabled(), config.botName()
        );
        SessionBootstrapBuffer bootstrapBuffer = new SessionBootstrapBuffer(
                Clock.systemUTC(), groupMessages::isActivated
        );

        AtomicReference<MessageProcessingPipeline> pipelineRef = new AtomicReference<>();
        AtomicReference<QqGatewayClient> gatewayRef = new AtomicReference<>();
        AdminCommandService admin = new AdminCommandService(
                groupMessages, groupChat,
                () -> pipelineRef.get().stats(),
                () -> gatewayRef.get() != null && gatewayRef.get().isConnected(),
                resilient,
                config.image().thinkingEnabled(),
                bootstrapBuffer
        );
        List<CommandSpec> additionalCommands = List.of(
                new CommandSpec("/搜索", "联网搜索并结合群上下文回答", false, true,
                        event -> groupChat.searchAndAnswer(event,
                                event.content().strip().substring("/搜索".length()).strip())),
                new CommandSpec("/解析", "解析网页正文和图片信息", false, true,
                        event -> groupChat.parseAndAnswer(event,
                                event.content().strip().substring("/解析".length()).strip())),
                new CommandSpec("/深度思考", "开启/关闭当前群深度思考 on|off|default", true, true,
                        event -> admin.thinking(event.groupOpenid(),
                                event.content().strip().substring("/深度思考".length()).strip())),
                new CommandSpec("/重置", "清空上下文并启动新会话", true, false,
                        event -> admin.reset(event.groupOpenid())),
                new CommandSpec("/停止记录", "暂停当前群新消息入史", true, false,
                        event -> admin.stop(event.groupOpenid())),
                new CommandSpec("/恢复记录", "恢复当前群消息入史", true, false,
                        event -> admin.resume(event.groupOpenid())),
                new CommandSpec("/状态", "查看机器人和当前群状态", true, false,
                        event -> admin.status(event.groupOpenid()))
        );
        CommandDispatcher dispatcher = new CommandDispatcher(
                checkInService, luckService, imageRecognitionService,
                new PermissionService(config.security()), additionalCommands, groupChat::thinkingEnabled,
                config.botName()
        );
        QqGroupMessageSender sender = new QqGroupMessageSender(apiClient, rateLimiter, runtime, resilient);
        BotMessageHandler messageHandler = new BotMessageHandler(
                dispatcher,
                new ProcessedMessageRepository(database),
                groupMessages,
                new MessageContentService(imageRecognitionService),
                groupChat,
                sender,
                Clock.systemUTC(),
                rateLimiter,
                runtime,
                bootstrapBuffer
        );
        MessageProcessingPipeline pipeline = new MessageProcessingPipeline(messageHandler, runtime);
        pipelineRef.set(pipeline);
        QqGatewayClient gatewayClient = new QqGatewayClient(
                webSocketHttp, objectMapper, apiClient, tokenProvider, pipeline::submit
        );
        gatewayRef.set(gatewayClient);
        CommandPanelService panelService = new CommandPanelService(
                apiClient, objectMapper, dispatcher.panelItems()
        );

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            gatewayClient.close();
            pipeline.close();
            groupChat.close();
            database.close();
            LogManager.shutdown();
        }, "conpet-shutdown"));

        try {
            panelService.synchronize();
        } catch (RuntimeException e) {
            log.error("同步 QQ 指令面板失败，将继续提供 @{} 功能：{}", config.botName(), e.getMessage());
        }
        gatewayClient.start();
        log.info("{} QQ 机器人已启动", config.botName());
        Thread.currentThread().join();
    }
}
