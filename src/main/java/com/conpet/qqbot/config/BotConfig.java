package com.conpet.qqbot.config;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

public final class BotConfig {
    public static final String DEFAULT_BOT_NAME = "Conpet";
    public static final String DEFAULT_BOCHA_BASE_URL = "https://api.bochaai.com";
    public static final String DEFAULT_DEEPSEEK_BASE_URL = "https://api.deepseek.com";

    private final String botName;
    private final String appId;
    private final String appSecret;
    private final Path databasePath;
    private final String apiBaseUrl;
    private final String bochaApiKey;
    private final String bochaBaseUrl;
    private final String deepSeekApiKey;
    private final String deepSeekBaseUrl;
    private final ImageRecognitionConfig image;
    private final RuntimeConfig runtime;
    private final SearchSettings search;
    private final SecurityConfig security;

    public BotConfig(String appId, String appSecret, Path databasePath, String apiBaseUrl) {
        this(
                appId, appSecret, databasePath, apiBaseUrl,
                "", DEFAULT_BOCHA_BASE_URL,
                "", DEFAULT_DEEPSEEK_BASE_URL
        );
    }

    public BotConfig(
            String appId,
            String appSecret,
            Path databasePath,
            String apiBaseUrl,
            String bochaApiKey,
            String bochaBaseUrl,
            String deepSeekApiKey,
            String deepSeekBaseUrl
    ) {
        this(
                appId, appSecret, databasePath, apiBaseUrl,
                bochaApiKey, bochaBaseUrl, deepSeekApiKey, deepSeekBaseUrl,
                ImageRecognitionConfig.disabled()
        );
    }

    public BotConfig(
            String appId,
            String appSecret,
            Path databasePath,
            String apiBaseUrl,
            String bochaApiKey,
            String bochaBaseUrl,
            String deepSeekApiKey,
            String deepSeekBaseUrl,
            ImageRecognitionConfig image
    ) {
        this(
                appId, appSecret, databasePath, apiBaseUrl, bochaApiKey, bochaBaseUrl,
                deepSeekApiKey, deepSeekBaseUrl, image,
                RuntimeConfig.defaults(), SearchSettings.defaults(), SecurityConfig.defaults()
        );
    }

    public BotConfig(
            String appId,
            String appSecret,
            Path databasePath,
            String apiBaseUrl,
            String bochaApiKey,
            String bochaBaseUrl,
            String deepSeekApiKey,
            String deepSeekBaseUrl,
            ImageRecognitionConfig image,
            RuntimeConfig runtime,
            SearchSettings search,
            SecurityConfig security
    ) {
        this(
                appId, appSecret, databasePath, apiBaseUrl, bochaApiKey, bochaBaseUrl,
                deepSeekApiKey, deepSeekBaseUrl, image, runtime, search, security, DEFAULT_BOT_NAME
        );
    }

    public BotConfig(
            String appId,
            String appSecret,
            Path databasePath,
            String apiBaseUrl,
            String bochaApiKey,
            String bochaBaseUrl,
            String deepSeekApiKey,
            String deepSeekBaseUrl,
            ImageRecognitionConfig image,
            RuntimeConfig runtime,
            SearchSettings search,
            SecurityConfig security,
            String botName
    ) {
        this.botName = normalizeBotName(botName);
        this.appId = appId;
        this.appSecret = appSecret;
        this.databasePath = databasePath;
        this.apiBaseUrl = normalizeBaseUrl(apiBaseUrl);
        this.bochaApiKey = bochaApiKey == null ? "" : bochaApiKey.strip();
        this.bochaBaseUrl = normalizeBaseUrl(bochaBaseUrl);
        this.deepSeekApiKey = deepSeekApiKey == null ? "" : deepSeekApiKey.strip();
        this.deepSeekBaseUrl = normalizeBaseUrl(deepSeekBaseUrl);
        this.image = image;
        this.runtime = runtime;
        this.search = search;
        this.security = security;
    }

    private static String normalizeBaseUrl(String baseUrl) {
        return baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
    }

    private static String normalizeBotName(String botName) {
        String value = botName == null ? "" : botName.strip();
        if (value.isEmpty()) {
            return DEFAULT_BOT_NAME;
        }
        if (value.codePointCount(0, value.length()) > 32
                || value.codePoints().anyMatch(codePoint -> Character.isISOControl(codePoint))) {
            throw new IllegalArgumentException("bot.name 不能超过 32 个字符，且不能包含换行或控制字符");
        }
        return value;
    }

    public static BotConfig load() {
        Map<String, String> environment = System.getenv();
        String configPath = System.getProperty("conpet.config", "");
        if (configPath.isBlank()) {
            configPath = environment.getOrDefault("CONPET_CONFIG", "");
        }
        boolean defaultConfig = configPath.isBlank();
        if (defaultConfig) {
            configPath = "application.yml";
        }
        Path path = Path.of(configPath);
        if (defaultConfig && !Files.exists(path)) {
            copyBundledTemplate(path);
        }
        return load(path, environment);
    }

    static void copyBundledTemplate(Path configPath) {
        Path target = configPath.toAbsolutePath().normalize();
        try (InputStream template = BotConfig.class.getResourceAsStream("/application.example.yml")) {
            if (template == null) {
                throw new IllegalStateException("Jar 中缺少内置配置模板 application.example.yml");
            }
            Path parent = target.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.copy(template, target);
        } catch (java.nio.file.FileAlreadyExistsException ignored) {
            // 其他并发进程已经生成配置文件，直接使用现有文件。
        } catch (IOException e) {
            throw new IllegalStateException("从内置模板生成配置文件失败：" + target, e);
        }
    }

    public static BotConfig load(Path configPath) {
        return load(configPath, System.getenv());
    }

    static BotConfig load(Path configPath, Map<String, String> environment) {
        Path normalizedPath = configPath.toAbsolutePath().normalize();
        JsonNode root = readYaml(normalizedPath);
        String appId = value(root, environment, "QQ_APP_ID", null, true, "qq", "app-id");
        String appSecret = value(root, environment, "QQ_APP_SECRET", null, true, "qq", "app-secret");
        String botName = value(root, environment, "BOT_NAME", DEFAULT_BOT_NAME, false, "bot", "name");
        String database = value(root, environment, "QQ_DB_PATH", "./conpet.db", false, "database", "path");
        String apiBaseUrl = value(
                root, environment, "QQ_API_BASE_URL", "https://api.bot.qq.com", false,
                "qq", "api-base-url"
        );
        String bochaApiKey = value(
                root, environment, "BOCHA_API_KEY", "", false, "search", "bocha", "api-key"
        );
        String bochaBaseUrl = value(
                root, environment, "BOCHA_API_BASE_URL", DEFAULT_BOCHA_BASE_URL, false,
                "search", "bocha", "base-url"
        );
        String deepSeekApiKey = value(
                root, environment, "DEEPSEEK_API_KEY", "", false, "search", "deepseek", "api-key"
        );
        String deepSeekBaseUrl = value(
                root, environment, "DEEPSEEK_API_BASE_URL", DEFAULT_DEEPSEEK_BASE_URL, false,
                "search", "deepseek", "base-url"
        );
        ImageRecognitionConfig image = new ImageRecognitionConfig(
                booleanValue(root, environment, "IMAGE_ENABLED", false, "image", "enabled"),
                intValue(root, environment, "IMAGE_MAX_IMAGES", 10, "image", "max-images"),
                intValue(root, environment, "IMAGE_MAX_FILE_SIZE_MB", 10, "image", "max-file-size-mb"),
                value(root, environment, "IMAGE_MODEL_API_KEY", deepSeekApiKey, false,
                        "image", "model", "api-key"),
                value(root, environment, "IMAGE_MODEL_BASE_URL", DEFAULT_DEEPSEEK_BASE_URL, false,
                        "image", "model", "base-url"),
                value(root, environment, "IMAGE_MODEL_NAME", "deepseek-flash", false,
                        "image", "model", "name"),
                booleanValue(root, environment, "IMAGE_MODEL_SUPPORTS_VISION", true,
                        "image", "model", "supports-vision"),
                value(root, environment, "IMAGE_OCR_API_KEY", deepSeekApiKey, false,
                        "image", "ocr", "api-key"),
                value(root, environment, "IMAGE_OCR_BASE_URL", DEFAULT_DEEPSEEK_BASE_URL, false,
                        "image", "ocr", "base-url"),
                value(root, environment, "IMAGE_OCR_PROVIDER", "tesseract", false,
                        "image", "ocr", "provider"),
                value(root, environment, "IMAGE_OCR_TESSDATA_PATH", ".", false,
                        "image", "ocr", "tessdata-path"),
                value(root, environment, "IMAGE_OCR_LANGUAGE", "chi_sim+eng", false,
                        "image", "ocr", "language"),
                booleanValue(root, environment, "IMAGE_OCR_AUTO_DOWNLOAD", true,
                        "image", "ocr", "auto-download"),
                booleanValue(root, environment, "MODEL_THINKING_ENABLED", false,
                        "image", "model", "thinking-enabled"),
                value(root, environment, "MODEL_THINKING_FORMAT", "auto", false,
                        "image", "model", "thinking-format")
        );
        RuntimeConfig defaults = RuntimeConfig.defaults();
        RuntimeConfig runtime = new RuntimeConfig(
                intValue(root, environment, "RUNTIME_QUEUE_CAPACITY", defaults.queueCapacity(), "runtime", "queue-capacity"),
                intValue(root, environment, "RUNTIME_PER_GROUP_AI_QUEUE", defaults.perGroupAiQueue(), "runtime", "per-group-ai-queue"),
                intValue(root, environment, "RUNTIME_COMMAND_THREADS", defaults.commandThreads(), "runtime", "command-threads"),
                intValue(root, environment, "RUNTIME_AI_THREADS", defaults.aiThreads(), "runtime", "ai-threads"),
                intValue(root, environment, "RUNTIME_QQ_TIMEOUT_SECONDS", defaults.qqTimeoutSeconds(), "runtime", "qq-timeout-seconds"),
                intValue(root, environment, "RUNTIME_SEARCH_TIMEOUT_SECONDS", defaults.searchTimeoutSeconds(), "runtime", "search-timeout-seconds"),
                intValue(root, environment, "RUNTIME_MODEL_TIMEOUT_SECONDS", defaults.modelTimeoutSeconds(), "runtime", "model-timeout-seconds"),
                intValue(root, environment, "RUNTIME_RETRY_ATTEMPTS", defaults.retryAttempts(), "runtime", "retry-attempts"),
                intValue(root, environment, "RUNTIME_CIRCUIT_FAILURE_THRESHOLD", defaults.circuitFailureThreshold(), "runtime", "circuit-failure-threshold"),
                intValue(root, environment, "RUNTIME_CIRCUIT_OPEN_SECONDS", defaults.circuitOpenSeconds(), "runtime", "circuit-open-seconds"),
                intValue(root, environment, "RUNTIME_AI_MEMBER_PER_MINUTE", defaults.aiMemberPerMinute(), "runtime", "ai-member-per-minute"),
                intValue(root, environment, "RUNTIME_AI_GROUP_PER_MINUTE", defaults.aiGroupPerMinute(), "runtime", "ai-group-per-minute"),
                intValue(root, environment, "RUNTIME_SEARCH_GROUP_PER_MINUTE", defaults.searchGroupPerMinute(), "runtime", "search-group-per-minute"),
                intValue(root, environment, "RUNTIME_QQ_GLOBAL_PER_MINUTE", defaults.qqGlobalPerMinute(), "runtime", "qq-global-per-minute"),
                intValue(root, environment, "RUNTIME_QQ_GROUP_PER_MINUTE", defaults.qqGroupPerMinute(), "runtime", "qq-group-per-minute")
        );
        SearchSettings search = new SearchSettings(
                value(root, environment, "SEARCH_DEFAULT_PROVIDER", "bocha", false, "search", "default-provider"),
                booleanValue(root, environment, "SEARCH_FALLBACK_ENABLED", true, "search", "fallback-enabled"),
                intValue(root, environment, "SEARCH_RESULT_COUNT", 5, "search", "result-count")
        );
        SecurityConfig security = new SecurityConfig(stringSet(
                root, environment, "BOT_ADMINS", "security", "bot-admins"
        ));
        return new BotConfig(
                appId,
                appSecret,
                Path.of(database).toAbsolutePath().normalize(),
                apiBaseUrl,
                bochaApiKey,
                bochaBaseUrl,
                deepSeekApiKey,
                deepSeekBaseUrl,
                image,
                runtime,
                search,
                security,
                botName
        );
    }

    private static JsonNode readYaml(Path configPath) {
        if (!Files.isRegularFile(configPath)) {
            throw new IllegalStateException(
                    "配置文件不存在：" + configPath + "，请复制 application.example.yml 为 application.yml"
            );
        }
        try (InputStream input = Files.newInputStream(configPath)) {
            JsonNode root = new ObjectMapper(new YAMLFactory()).readTree(input);
            if (root == null || !root.isObject()) {
                throw new IllegalStateException("配置文件必须包含 YAML 对象：" + configPath);
            }
            return root;
        } catch (IOException e) {
            throw new IllegalStateException("读取 YAML 配置失败：" + configPath, e);
        }
    }

    private static String value(
            JsonNode root,
            Map<String, String> environment,
            String environmentName,
            String defaultValue,
            boolean required,
            String... yamlPath
    ) {
        String environmentValue = environment.get(environmentName);
        if (environmentValue != null && !environmentValue.isBlank()) {
            return environmentValue.strip();
        }
        JsonNode node = root;
        for (String segment : yamlPath) {
            node = node.path(segment);
        }
        String value = node.isValueNode() && !node.isNull() ? node.asText("") : "";
        if (value.isBlank()) {
            value = defaultValue;
        }
        if (required && (value == null || value.isBlank())) {
            throw new IllegalStateException(
                    "缺少配置 " + String.join(".", yamlPath) + "，也可通过环境变量 " + environmentName + " 提供"
            );
        }
        return value == null ? "" : value.strip();
    }

    private static Set<String> stringSet(
            JsonNode root,
            Map<String, String> environment,
            String environmentName,
            String... yamlPath
    ) {
        String environmentValue = environment.get(environmentName);
        if (environmentValue != null && !environmentValue.isBlank()) {
            return Arrays.stream(environmentValue.split(","))
                    .map(String::strip).filter(value -> !value.isEmpty()).collect(Collectors.toSet());
        }
        JsonNode node = root;
        for (String segment : yamlPath) {
            node = node.path(segment);
        }
        if (!node.isArray()) {
            return Set.of();
        }
        return java.util.stream.StreamSupport.stream(node.spliterator(), false)
                .map(JsonNode::asText).map(String::strip).filter(value -> !value.isEmpty())
                .collect(Collectors.toSet());
    }

    private static boolean booleanValue(
            JsonNode root,
            Map<String, String> environment,
            String environmentName,
            boolean defaultValue,
            String... yamlPath
    ) {
        String value = value(root, environment, environmentName, String.valueOf(defaultValue), false, yamlPath);
        if (!"true".equalsIgnoreCase(value) && !"false".equalsIgnoreCase(value)) {
            throw new IllegalStateException(String.join(".", yamlPath) + " 必须是 true 或 false");
        }
        return Boolean.parseBoolean(value);
    }

    private static int intValue(
            JsonNode root,
            Map<String, String> environment,
            String environmentName,
            int defaultValue,
            String... yamlPath
    ) {
        String value = value(root, environment, environmentName, String.valueOf(defaultValue), false, yamlPath);
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException e) {
            throw new IllegalStateException(String.join(".", yamlPath) + " 必须是整数", e);
        }
    }

    public String botName() {
        return botName;
    }

    public String appId() {
        return appId;
    }

    public String appSecret() {
        return appSecret;
    }

    public Path databasePath() {
        return databasePath;
    }

    public String apiBaseUrl() {
        return apiBaseUrl;
    }

    public Optional<String> bochaApiKey() {
        return Optional.ofNullable(bochaApiKey).filter(key -> !key.isBlank());
    }

    public String bochaBaseUrl() {
        return bochaBaseUrl;
    }

    public Optional<String> deepSeekApiKey() {
        return Optional.ofNullable(deepSeekApiKey).filter(key -> !key.isBlank());
    }

    public String deepSeekBaseUrl() {
        return deepSeekBaseUrl;
    }

    public ImageRecognitionConfig image() {
        return image;
    }

    public RuntimeConfig runtime() {
        return runtime;
    }

    public SearchSettings search() {
        return search;
    }

    public SecurityConfig security() {
        return security;
    }

}
