# Conpet

Conpet 是一个基于 QQ 官方 OpenAPI 与 WebSocket 网关的 QQ 群机器人。本文档介绍配置文件的使用方法和各配置项的含义。

## 使用方法

### 1. 构建

需要 JDK 17 及以上版本和 Maven：

```bash
mvn clean package
```

构建产物为 `target/conpet-qq-bot.jar`（已包含全部依赖的可执行 Jar）。

### 2. 准备配置文件

首次运行时，程序会在当前目录自动生成 `application.yml`（由 Jar 内置模板复制而来）。也可以手动将 [application.example.yml](application.example.yml) 复制为 `application.yml`，然后至少填写 `qq.app-id` 和 `qq.app-secret`：

```bash
cp application.example.yml application.yml
```

```yaml
qq:
  app-id: "你的 AppID"
  app-secret: "你的 AppSecret"
```

配置文件查找优先级（从高到低）：

1. JVM 系统属性：`-Dconpet.config=配置文件路径`
2. 环境变量：`CONPET_CONFIG`
3. 默认：当前工作目录下的 `application.yml`

除 `qq.app-id` 和 `qq.app-secret` 外，其余配置项均可省略，会使用默认值。

### 3. 运行

```bash
java -jar target/conpet-qq-bot.jar

# 指定配置文件路径
java -Dconpet.config=/path/to/application.yml -jar target/conpet-qq-bot.jar
```

### 4. 环境变量覆盖

所有配置项都可以通过环境变量覆盖，环境变量的值优先于 YAML 中的配置。例如：

```bash
export QQ_APP_ID="你的 AppID"
export QQ_APP_SECRET="你的 AppSecret"
export DEEPSEEK_API_KEY="你的 DeepSeek API Key"
java -jar target/conpet-qq-bot.jar
```

各配置项对应的环境变量见下方表格。

## 配置文件说明

完整模板见 [application.example.yml](application.example.yml)，按功能分为 `bot`、`qq`、`database`、`search`、`security`、`image`、`runtime` 七个部分。

### bot

| 配置项 | 默认值 | 环境变量 | 说明 |
| --- | --- | --- | --- |
| `bot.name` | `Conpet` | `BOT_NAME` | 机器人名称，用于系统提示词、帮助文案和助手历史昵称；不超过 32 个字符，不能包含换行或控制字符 |

### qq

| 配置项 | 默认值 | 环境变量 | 说明 |
| --- | --- | --- | --- |
| `qq.app-id` | 无（必填） | `QQ_APP_ID` | QQ 开放平台机器人的 AppID |
| `qq.app-secret` | 无（必填） | `QQ_APP_SECRET` | QQ 开放平台机器人的 AppSecret |
| `qq.api-base-url` | `https://api.bot.qq.com` | `QQ_API_BASE_URL` | QQ 开放平台 API 地址 |

### database

| 配置项 | 默认值 | 环境变量 | 说明 |
| --- | --- | --- | --- |
| `database.path` | `./conpet.db` | `QQ_DB_PATH` | SQLite 数据库文件路径，用于保存群消息、签到等数据 |

### search

| 配置项 | 默认值 | 环境变量 | 说明 |
| --- | --- | --- | --- |
| `search.default-provider` | `bocha` | `SEARCH_DEFAULT_PROVIDER` | 默认联网搜索提供方，可选 `bocha` 或 `deepseek` |
| `search.fallback-enabled` | `true` | `SEARCH_FALLBACK_ENABLED` | 默认提供方失败时是否回退到另一个提供方 |
| `search.result-count` | `5` | `SEARCH_RESULT_COUNT` | 每次搜索返回的结果条数 |
| `search.bocha.api-key` | 空 | `BOCHA_API_KEY` | 博查搜索 API Key |
| `search.bocha.base-url` | `https://api.bochaai.com` | `BOCHA_API_BASE_URL` | 博查搜索 API 地址 |
| `search.deepseek.api-key` | 空 | `DEEPSEEK_API_KEY` | DeepSeek API Key；`image.model` 与 `image.ocr` 的 Key 留空时会复用此值 |
| `search.deepseek.base-url` | `https://api.deepseek.com` | `DEEPSEEK_API_BASE_URL` | DeepSeek API 地址 |

### security

| 配置项 | 默认值 | 环境变量 | 说明 |
| --- | --- | --- | --- |
| `security.bot-admins` | `[]` | `BOT_ADMINS`（多个用逗号分隔） | 机器人管理员的 `member_openid` 列表；群主和群管理员默认也拥有管理权限 |

### image

图片识别与 AI 对话模型配置。`image.model.api-key`（未设置时复用 `search.deepseek.api-key`）为 AI 对话、图片识别、联网搜索与网页解析所必需，留空时相关功能不可用。

| 配置项 | 默认值 | 环境变量 | 说明 |
| --- | --- | --- | --- |
| `image.enabled` | `false` | `IMAGE_ENABLED` | 是否启用图片识别功能（示例模板中设为 `true`） |
| `image.max-images` | `10` | `IMAGE_MAX_IMAGES` | 单条消息最多处理的图片数量，范围 1～50 |
| `image.max-file-size-mb` | `10` | `IMAGE_MAX_FILE_SIZE_MB` | 单张图片最大体积（MB），范围 1～32 |
| `image.model.api-key` | 复用 `search.deepseek.api-key` | `IMAGE_MODEL_API_KEY` | 对话/视觉模型 API Key |
| `image.model.base-url` | `https://api.deepseek.com` | `IMAGE_MODEL_BASE_URL` | 模型接口地址，OpenAI 兼容格式 |
| `image.model.name` | `deepseek-flash` | `IMAGE_MODEL_NAME` | 模型名称 |
| `image.model.supports-vision` | `true` | `IMAGE_MODEL_SUPPORTS_VISION` | 模型是否支持图片输入；设为 `false` 时自动走 OCR 降级（先识别文字再交给模型回答） |
| `image.model.thinking-enabled` | `false` | `MODEL_THINKING_ENABLED` | 是否默认开启深度思考；可用管理员指令 `/深度思考 on\|off\|default` 按群覆盖 |
| `image.model.thinking-format` | `auto` | `MODEL_THINKING_FORMAT` | 深度思考请求格式，可选 `auto`、`deepseek`、`openai`；`auto` 按模型名和 base-url 自动识别 DeepSeek，其余按 OpenAI 兼容格式 |
| `image.ocr.provider` | `tesseract` | `IMAGE_OCR_PROVIDER` | OCR 方式，可选 `tesseract`（本地识别）或 `deepseek`（云端识别） |
| `image.ocr.api-key` | 复用 `search.deepseek.api-key` | `IMAGE_OCR_API_KEY` | 仅 `deepseek` OCR 使用 |
| `image.ocr.base-url` | `https://api.deepseek.com` | `IMAGE_OCR_BASE_URL` | 仅 `deepseek` OCR 使用 |
| `image.ocr.tessdata-path` | `.` | `IMAGE_OCR_TESSDATA_PATH` | 仅本地 Tesseract 使用，存放语言包的 tessdata 目录 |
| `image.ocr.language` | `chi_sim+eng` | `IMAGE_OCR_LANGUAGE` | 仅本地 Tesseract 使用，识别语言，多个用 `+` 连接 |
| `image.ocr.auto-download` | `true` | `IMAGE_OCR_AUTO_DOWNLOAD` | 仅本地 Tesseract 使用，缺少语言包时是否自动从 `tesseract-ocr/tessdata_fast` 官方仓库下载 |

### runtime

运行队列、超时、重试熔断与限流参数。

| 配置项 | 默认值 | 环境变量 | 说明 |
| --- | --- | --- | --- |
| `runtime.queue-capacity` | `200` | `RUNTIME_QUEUE_CAPACITY` | 指令队列与群任务队列的容量，队列满时新消息会被降级处理或丢弃 |
| `runtime.per-group-ai-queue` | `10` | `RUNTIME_PER_GROUP_AI_QUEUE` | 单个群同时排队的 @ 机器人（AI）任务上限 |
| `runtime.command-threads` | `4` | `RUNTIME_COMMAND_THREADS` | 指令处理线程数 |
| `runtime.ai-threads` | `2` | `RUNTIME_AI_THREADS` | AI 任务处理线程数 |
| `runtime.qq-timeout-seconds` | `30` | `RUNTIME_QQ_TIMEOUT_SECONDS` | QQ API 请求超时时间（秒） |
| `runtime.search-timeout-seconds` | `20` | `RUNTIME_SEARCH_TIMEOUT_SECONDS` | 搜索与网页解析请求超时时间（秒） |
| `runtime.model-timeout-seconds` | `90` | `RUNTIME_MODEL_TIMEOUT_SECONDS` | 模型请求超时时间（秒） |
| `runtime.retry-attempts` | `2` | `RUNTIME_RETRY_ATTEMPTS` | 外部请求失败时的重试次数 |
| `runtime.circuit-failure-threshold` | `3` | `RUNTIME_CIRCUIT_FAILURE_THRESHOLD` | 熔断器失败阈值，连续失败达到该次数后触发熔断 |
| `runtime.circuit-open-seconds` | `60` | `RUNTIME_CIRCUIT_OPEN_SECONDS` | 熔断开启持续时间（秒） |
| `runtime.ai-member-per-minute` | `5` | `RUNTIME_AI_MEMBER_PER_MINUTE` | 每个成员每分钟可触发的 AI 请求次数上限 |
| `runtime.ai-group-per-minute` | `20` | `RUNTIME_AI_GROUP_PER_MINUTE` | 每个群每分钟可触发的 AI 请求次数上限 |
| `runtime.search-group-per-minute` | `5` | `RUNTIME_SEARCH_GROUP_PER_MINUTE` | 每个群每分钟搜索/网页解析次数上限 |
| `runtime.qq-global-per-minute` | `25` | `RUNTIME_QQ_GLOBAL_PER_MINUTE` | QQ API 全局每分钟调用上限 |
| `runtime.qq-group-per-minute` | `15` | `RUNTIME_QQ_GROUP_PER_MINUTE` | QQ API 每个群每分钟调用上限 |

## 许可证

本项目采用 [MIT](LICENSE) 协议。
