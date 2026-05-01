package com.smartlearing.smartlearning.modules.article.service.impl;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.smartlearing.smartlearning.modules.ai.service.AiModelRuntimeConfigService;
import com.smartlearing.smartlearning.modules.article.service.ArticleAssistantService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.net.ConnectException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
/**
 * 文件说明：ArticleAssistant 服务实现，落地 文章模块的核心业务逻辑。
 */

@Service
public class ArticleAssistantServiceImpl implements ArticleAssistantService {

  private static final Set<String> SUPPORTED_ACTIONS = Set.of("summary", "title", "polish", "logic");
  private static final String DEFAULT_ACTION = "summary";
  private static final String DEFAULT_MODEL = "Pro/zai-org/GLM-4.7";

  private static final int MAX_TITLE_LENGTH = 80;
  private static final int MAX_CONTENT_LENGTH = 12000;
  private static final int MAX_CONTENT_PROMPT_LENGTH = 6000;

  private static final int SUMMARY_CHAR_LIMIT = 100;
  private static final int DEFAULT_POLISH_TARGET_LENGTH = 300;
  private static final int MIN_TARGET_LENGTH = 80;
  private static final int MAX_TARGET_LENGTH = 1200;

  private static final int DEFAULT_TIMEOUT_SECONDS = 180;
  private static final int DEFAULT_RETRY_COUNT = 2;
  private static final int DEFAULT_MAX_TOKENS = 1200;

  private static final String SYSTEM_PROMPT = "你是一个面向中文学习社区的写作助手。"
      + "最终答案只允许输出简体中文。"
      + "不要输出思考过程。"
      + "只返回严格 JSON。";

  private final ObjectMapper objectMapper;
  private final HttpClient httpClient;
  private final AiModelRuntimeConfigService runtimeConfigService;
  private final AiModelRuntimeConfigService.RuntimeConfig fallbackConfig;

  public ArticleAssistantServiceImpl(
      ObjectMapper objectMapper,
      AiModelRuntimeConfigService runtimeConfigService,
      @Value("${siliconflow.api-key:}") String apiKey,
      @Value("${siliconflow.base-url:https://api.siliconflow.cn/v1}") String baseUrl,
      @Value("${siliconflow.model:" + DEFAULT_MODEL + "}") String model,
      @Value("${siliconflow.request-timeout-seconds:180}") Integer timeoutSeconds,
      @Value("${siliconflow.max-retry-count:2}") Integer retryCount,
      @Value("${siliconflow.max-tokens:1200}") Integer maxTokens) {
    this.objectMapper = objectMapper;
    this.httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(12)).build();
    this.runtimeConfigService = runtimeConfigService;
    this.fallbackConfig = new AiModelRuntimeConfigService.RuntimeConfig(
        "SiliconFlow",
        "https://siliconflow.cn",
        normalizeBaseUrl(baseUrl),
        apiKey == null ? "" : apiKey.trim(),
        model == null || model.isBlank() ? DEFAULT_MODEL : model.trim(),
        timeoutSeconds == null ? DEFAULT_TIMEOUT_SECONDS : Math.max(30, Math.min(timeoutSeconds, 240)),
        retryCount == null ? DEFAULT_RETRY_COUNT : Math.max(0, Math.min(retryCount, 3)),
        maxTokens == null ? DEFAULT_MAX_TOKENS : Math.max(400, Math.min(maxTokens, 2000)),
        0.4D);
  }

  @Override
  // 执行文章 AI 助手主流程，并返回标题、正文或摘要等结果。
  public Map<String, Object> runAssistant(String title, String content, String action) {
    String normalizedAction = normalizeAction(action);
    String normalizedTitle = normalizeTitle(title);
    String normalizedContent = normalizeContent(content);
    int normalizedTargetLength = resolveTargetLength(normalizedAction);

    validateInput(normalizedAction, normalizedTitle, normalizedContent);
    AssistantPayload payload;
    boolean usedLocalFallback = false;
    String fallbackReason = "";
    AiModelRuntimeConfigService.RuntimeConfig runtimeConfig = resolveRuntimeConfig();
    try {
      ensureApiKey(runtimeConfig);

      String prompt = buildPrompt(normalizedAction, normalizedTitle, normalizedContent, normalizedTargetLength);
      int actionMaxTokens = resolveActionMaxTokens(runtimeConfig, normalizedAction, normalizedTargetLength);
      String modelText = requestCompletionWithRetry(runtimeConfig, SYSTEM_PROMPT, prompt, actionMaxTokens);

      payload = parseAssistantPayload(modelText, normalizedAction);
    } catch (RuntimeException ex) {
      usedLocalFallback = true;
      fallbackReason = ex.getMessage() == null ? "" : ex.getMessage().trim();
      payload = buildLocalPayload(normalizedAction, normalizedTitle, normalizedContent, normalizedTargetLength);
    }

    String resultTitle = resolveTitle(payload.title, normalizedAction, normalizedTitle);
    String resultContent = resolveContent(payload.content, normalizedAction, normalizedTitle, normalizedContent,
        normalizedTargetLength);
    String resultSummary = resolveSummary(payload.summary, normalizedAction, normalizedTitle, normalizedContent,
        resultContent);

    Map<String, Object> resp = new HashMap<>();
    resp.put("title", resultTitle);
    resp.put("content", resultContent);
    resp.put("summary", resultSummary);
    resp.put("action", normalizedAction);
    resp.put("model", usedLocalFallback ? "local-fallback" : runtimeConfig.model());
    resp.put("fallback", usedLocalFallback);
    if (usedLocalFallback && !fallbackReason.isEmpty()) {
      resp.put("fallbackReason", fallbackReason);
    }
    return resp;
  }

  // 校验 AI 助手请求参数是否合法。
  private void validateInput(String action, String title, String content) {
    if (title.isEmpty() && content.isEmpty()) {
      throw new IllegalArgumentException("标题或内容不能为空");
    }
    if (!"title".equals(action) && content.isEmpty()) {
      throw new IllegalArgumentException("正文内容不能为空");
    }
  }

  // 在请求模型前确认 API Key 已正确配置。
  private AiModelRuntimeConfigService.RuntimeConfig resolveRuntimeConfig() {
    return runtimeConfigService.resolveRequired();
  }

  private void ensureApiKey(AiModelRuntimeConfigService.RuntimeConfig runtimeConfig) {
    if (runtimeConfig.apiKey().isEmpty()) {
      throw new IllegalArgumentException(runtimeConfigService.requiredConfigMessage() + "：缺少 API Key");
    }
  }

  // 规整助手动作类型，限制在支持的能力范围内。
  private String normalizeAction(String action) {
    String normalized = action == null ? "" : action.trim().toLowerCase(Locale.ROOT);
    if (normalized.isEmpty()) {
      return DEFAULT_ACTION;
    }
    if (!SUPPORTED_ACTIONS.contains(normalized)) {
      throw new IllegalArgumentException("不支持的 AI 操作：" + normalized);
    }
    return normalized;
  }

  // 清洗并裁剪标题文本。
  private String normalizeTitle(String title) {
    String normalized = title == null ? "" : title.trim();
    if (normalized.length() > MAX_TITLE_LENGTH) {
      normalized = normalized.substring(0, MAX_TITLE_LENGTH);
    }
    return normalized;
  }

  // 清洗并裁剪正文内容。
  private String normalizeContent(String content) {
    String normalized = content == null ? "" : content.trim();
    if (normalized.length() > MAX_CONTENT_LENGTH) {
      normalized = normalized.substring(0, MAX_CONTENT_LENGTH);
    }
    return normalized;
  }

  // 根据助手动作选择内部默认目标长度。
  private int resolveTargetLength(String action) {
    return switch (action) {
      case "summary" -> SUMMARY_CHAR_LIMIT;
      case "polish" -> DEFAULT_POLISH_TARGET_LENGTH;
      default -> DEFAULT_POLISH_TARGET_LENGTH;
    };
  }

  // 根据不同助手动作估算所需的最大输出 token。
  private int resolveActionMaxTokens(AiModelRuntimeConfigService.RuntimeConfig runtimeConfig, String action, int targetLength) {
    int suggested = switch (action) {
      case "summary" -> 280;
      case "title" -> 220;
      case "polish" -> Math.max(700, targetLength + 450);
      case "logic" -> 520;
      default -> 520;
    };

    return Math.max(220, Math.min(suggested, runtimeConfig.maxTokens()));
  }

  // 根据动作类型构建对应的 AI 提示词。
  private String buildPrompt(String action, String title, String content, int targetLength) {
    StringBuilder prompt = new StringBuilder();
    prompt.append("任务类型：").append(switch (action) {
      case "summary" -> "生成摘要";
      case "title" -> "生成标题";
      case "polish" -> "润色改写";
      case "logic" -> "逻辑检查";
      default -> "通用写作辅助";
    }).append("\n");

    if (!title.isBlank()) {
      prompt.append("标题：").append(title).append("\n");
    }
    if (!content.isBlank()) {
      prompt.append("参考内容：\n").append(trimForPrompt(content, MAX_CONTENT_PROMPT_LENGTH)).append("\n\n");
    }

    prompt.append("要求：\n");
    switch (action) {
      case "summary" -> {
        prompt.append("- 生成一条简洁摘要。\n");
        prompt.append("- 摘要长度不超过 ").append(targetLength).append(" 个中文字符。\n");
        prompt.append("- 保留核心结论与关键信息依据。\n");
      }
      case "title" -> {
        prompt.append("- 为这段内容生成一个优化后的标题。\n");
        prompt.append("- 标题长度控制在 12 到 28 个中文字符之间。\n");
        prompt.append("- 保持客观准确，避免标题党。\n");
      }
      case "polish" -> {
        prompt.append("- 在保留核心含义的前提下润色并改写内容。\n");
        prompt.append("- 提升可读性、连贯性和整体结构。\n");
        prompt.append("- 输出长度约为 ").append(targetLength).append(" 个中文字符。\n");
      }
      case "logic" -> {
        prompt.append("- 给出逻辑与结构优化清单。\n");
        prompt.append("- 使用简短的条目式表达。\n");
      }
      default -> {
      }
    }

    prompt.append("\n输出格式（只允许严格 JSON）：\n");
    prompt.append("{\n");
    prompt.append("  \"title\": \"...\",\n");
    prompt.append("  \"content\": \"...\",\n");
    prompt.append("  \"summary\": \"...\"\n");
    prompt.append("}\n");
    prompt.append("未使用的字段请返回空字符串。\n");
    prompt.append("不要输出 Markdown 代码块、不要增加额外字段、不要附加解释。\n");
    return prompt.toString();
  }

  // 对超长正文做软截断，避免提示词过大。
  private String trimForPrompt(String content, int maxLength) {
    if (content.length() <= maxLength) {
      return content;
    }
    return content.substring(0, maxLength);
  }

  // 为 AI 请求增加有限次重试，提高网络波动下的成功率。
  private String requestCompletionWithRetry(AiModelRuntimeConfigService.RuntimeConfig runtimeConfig, String systemPrompt, String userPrompt, int requestMaxTokens) {
    RuntimeException last = null;
    for (int attempt = 0; attempt <= runtimeConfig.retryCount(); attempt++) {
      try {
        int attemptTokens = Math.max(220, requestMaxTokens - attempt * 140);
        return requestCompletion(runtimeConfig, systemPrompt, userPrompt, attemptTokens);
      } catch (RuntimeException ex) {
        last = ex;
        if (!isRetryable(ex) || attempt == runtimeConfig.retryCount()) {
          throw ex;
        }
      }
    }
    throw last == null ? new RuntimeException("AI 请求失败") : last;
  }

  // 发起真实的模型补全请求并返回原始结果文本。
  private String requestCompletion(AiModelRuntimeConfigService.RuntimeConfig runtimeConfig, String systemPrompt, String userPrompt, int completionMaxTokens) {
    try {
      ObjectNode payload = objectMapper.createObjectNode();
      payload.put("model", runtimeConfig.model());
      payload.put("temperature", runtimeConfig.temperature());
      payload.put("stream", false);
      payload.put("max_tokens", completionMaxTokens);

      ArrayNode messages = payload.putArray("messages");
      messages.addObject().put("role", "system").put("content", systemPrompt);
      messages.addObject().put("role", "user").put("content", userPrompt);

      HttpRequest request = HttpRequest.newBuilder()
          .uri(URI.create(runtimeConfig.baseUrl() + "/chat/completions"))
          .timeout(Duration.ofSeconds(runtimeConfig.timeoutSeconds()))
          .header("Content-Type", "application/json")
          .header("Authorization", "Bearer " + runtimeConfig.apiKey())
          .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(payload), StandardCharsets.UTF_8))
          .build();

      HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
      int statusCode = response.statusCode();
      if (statusCode >= 400) {
        String message = resolveErrorMessage(response.body(), statusCode);
        if (statusCode < 500) {
          throw new IllegalArgumentException(message);
        }
        throw new RuntimeException(message);
      }

      return extractCompletionContent(response.body());
    } catch (HttpTimeoutException e) {
      throw new RuntimeException("AI 请求超时，请稍后重试", e);
    } catch (ConnectException e) {
      throw new RuntimeException("AI 网络连接失败，请稍后重试", e);
    } catch (IOException e) {
      throw new RuntimeException("AI 网络异常，请稍后重试", e);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new RuntimeException("AI 请求被中断", e);
    }
  }

  // 从模型响应 JSON 中提取正文输出。
  private String extractCompletionContent(String responseBody) throws IOException {
    JsonNode root = objectMapper.readTree(responseBody);
    JsonNode choices = root.path("choices");
    if (!choices.isArray() || choices.isEmpty()) {
      throw new RuntimeException("AI 返回结果为空，请稍后重试");
    }

    JsonNode messageNode = choices.get(0).path("message");
    String content = messageNode.path("content").asText("").trim();

    if (content.isEmpty()) {
      JsonNode contentNode = messageNode.get("content");
      if (contentNode != null && contentNode.isArray()) {
        StringBuilder sb = new StringBuilder();
        for (JsonNode part : contentNode) {
          String text = part.path("text").asText("").trim();
          if (!text.isEmpty()) {
            if (!sb.isEmpty()) {
              sb.append("\n");
            }
            sb.append(text);
          }
        }
        content = sb.toString().trim();
      }
    }

    if (content.isEmpty()) {
      String reasoning = messageNode.path("reasoning_content").asText("").trim();
      if (!reasoning.isEmpty()) {
        content = reasoning;
      }
    }

    if (content.isEmpty()) {
      throw new RuntimeException("AI 返回内容为空，请稍后重试");
    }

    return content;
  }

  // 判断异常是否属于可重试的网络或限流错误。
  private boolean isRetryable(RuntimeException ex) {
    Throwable cause = ex.getCause();
    if (cause instanceof HttpTimeoutException || cause instanceof ConnectException) {
      return true;
    }

    String msg = ex.getMessage();
    if (msg == null) {
      return false;
    }

    String lower = msg.toLowerCase(Locale.ROOT);
    return lower.contains("timeout")
        || lower.contains("timed out")
        || lower.contains("connection")
        || lower.contains("status 429")
        || lower.contains("status 50");
  }

  // 解析 AI 接口错误体并转成可读提示。
  private String resolveErrorMessage(String responseBody, int statusCode) {
    try {
      JsonNode root = objectMapper.readTree(responseBody);
      String message = root.path("error").path("message").asText("").trim();
      if (!message.isEmpty()) {
        return "AI 接口异常（" + statusCode + "）：" + message;
      }
    } catch (Exception ignored) {
      // ignore parse error
    }
    return "AI 接口请求失败，状态码：" + statusCode;
  }

  // 解析模型返回内容，兼容 JSON 和纯文本两种返回形式。
  private AssistantPayload parseAssistantPayload(String modelText, String action) {
    String cleaned = stripCodeFence(modelText);

    JsonNode json = tryParseJson(cleaned);
    if (json != null && json.isObject()) {
      return new AssistantPayload(
          safeJsonString(json, "title"),
          safeJsonString(json, "content"),
          safeJsonString(json, "summary"));
    }

    return switch (action) {
      case "title" -> new AssistantPayload(cleaned, "", "");
      case "summary" -> new AssistantPayload("", "", cleaned);
      default -> new AssistantPayload("", cleaned, "");
    };
  }

  // 尝试把模型文本解析为 JSON 结构。
  private JsonNode tryParseJson(String text) {
    if (text == null || text.isBlank()) {
      return null;
    }

    try {
      return objectMapper.readTree(text);
    } catch (Exception ignored) {
      // fallback to substring parse
    }

    int start = text.indexOf('{');
    int end = text.lastIndexOf('}');
    if (start >= 0 && end > start) {
      String section = text.substring(start, end + 1);
      try {
        return objectMapper.readTree(section);
      } catch (Exception ignored) {
        return null;
      }
    }

    return null;
  }

  // 去掉模型可能包裹的 Markdown 代码块标记。
  private String stripCodeFence(String raw) {
    String text = raw == null ? "" : raw.trim();
    if (!text.startsWith("```")) {
      return text;
    }

    text = text.replaceFirst("(?s)^```(?:json)?\\s*", "");
    text = text.replaceFirst("\\s*```$", "");
    return text.trim();
  }

  // 安全读取 JSON 中的字符串字段。
  private String safeJsonString(JsonNode json, String field) {
    return json.path(field).asText("").trim();
  }

  // 结合模型结果和原始标题决定最终标题文本。
  private String resolveTitle(String candidate, String action, String originalTitle) {
    String normalizedCandidate = normalizeTitle(candidate);
    if (!normalizedCandidate.isEmpty()) {
      return normalizedCandidate;
    }

    if ("title".equals(action) && !originalTitle.isEmpty()) {
      return originalTitle;
    }

    return originalTitle;
  }

  // 结合模型结果和原始正文决定最终正文文本。
  private String resolveContent(String candidate, String action, String title, String originalContent, int targetLength) {
    String normalizedCandidate = normalizeContent(candidate);
    if (!normalizedCandidate.isEmpty()) {
      return normalizedCandidate;
    }

    if ("polish".equals(action)) {
      return originalContent;
    }

    if ("logic".equals(action)) {
      return "- 先明确核心论点\n- 每段聚焦一个子观点\n- 结尾补充可执行建议";
    }

    return originalContent;
  }

  // 结合模型结果与正文生成最终摘要。
  private String resolveSummary(String candidate, String action, String title, String originalContent, String finalContent) {
    String normalizedCandidate = normalizeSummary(candidate);
    if (!normalizedCandidate.isEmpty()) {
      return normalizedCandidate;
    }

    String source = "polish".equals(action) ? finalContent : originalContent;
    String generated = generateSimpleSummary(source);
    if (!generated.isEmpty()) {
      return generated;
    }

    return generateSimpleSummary(title);
  }


  // 当远端模型不可用时，构建本地兜底结果。
  private AssistantPayload buildLocalPayload(String action, String title, String content, int targetLength) {
    return switch (action) {
      case "title" -> new AssistantPayload(buildLocalTitle(title, content), "", "");
      case "summary" -> new AssistantPayload("", "", generateSimpleSummary(content.isBlank() ? title : content));
      case "polish" -> new AssistantPayload("", buildLocalPolishContent(title, content, targetLength), "");
      case "logic" -> new AssistantPayload("", buildLocalLogicChecklist(title, content), "");
      default -> new AssistantPayload("", content, generateSimpleSummary(content));
    };
  }

  // 本地兜底生成文章标题。
  private String buildLocalTitle(String title, String content) {
    String normalizedTitle = normalizeTitle(title);
    if (!normalizedTitle.isEmpty()) {
      return normalizedTitle;
    }

    String plain = toSingleLine(content);
    if (plain.isEmpty()) {
      return "学习笔记";
    }

    String prefix = plain.length() > 16 ? plain.substring(0, 16) : plain;
    return normalizeTitle(prefix + "：学习总结");
  }

  // 本地兜底生成润色后的正文。
  private String buildLocalPolishContent(String title, String content, int targetLength) {
    String normalized = content == null ? "" : content.trim();
    if (normalized.isEmpty()) {
      return "";
    }

    normalized = normalized
        .replaceAll("[ \t]+", " ")
        .replaceAll("[\r\n]{3,}", "\n\n")
        .trim();

    int plainLength = toSingleLine(normalized).length();
    if (plainLength >= Math.max(80, (int) (targetLength * 0.8))) {
      return normalized;
    }

    return normalized;
  }

  // 本地兜底生成逻辑检查清单。
  private String buildLocalLogicChecklist(String title, String content) {
    String normalizedTitle = normalizeTitle(title);
    String plain = toSingleLine(content);
    StringBuilder sb = new StringBuilder();

    if (normalizedTitle.isEmpty()) {
      sb.append("- [高] 缺少标题：建议先明确主题。\n");
    } else if (normalizedTitle.length() > 30) {
      sb.append("- [中] 标题偏长：建议控制在 18-28 字。\n");
    }

    if (plain.isEmpty()) {
      sb.append("- [高] 正文为空：请补充背景、观点和结论。\n");
    } else {
      if (plain.length() < 80) {
        sb.append("- [中] 正文较短：建议补充案例或步骤说明。\n");
      }
      if (!(plain.contains("总结") || plain.contains("结论") || plain.contains("建议"))) {
        sb.append("- [低] 结尾可加强：建议补充总结与下一步行动。\n");
      }
    }

    if (sb.isEmpty()) {
      sb.append("- [通过] 结构完整：标题、论点和结论较清晰。");
    }
    return sb.toString().trim();
  }

  // 规整模型摘要结果，避免过长或空白内容。
  private String normalizeSummary(String summary) {
    String normalized = toSingleLine(summary);
    if (normalized.isEmpty()) {
      return "";
    }

    if (normalized.length() > SUMMARY_CHAR_LIMIT) {
      normalized = normalized.substring(0, SUMMARY_CHAR_LIMIT);
    }

    return normalized.trim();
  }

  // 根据原始内容生成简易摘要。
  private String generateSimpleSummary(String source) {
    String text = toSingleLine(source);
    if (text.isEmpty()) {
      return "";
    }

    if (text.length() <= SUMMARY_CHAR_LIMIT) {
      return text;
    }

    String sliced = text.substring(0, SUMMARY_CHAR_LIMIT);
    int punctIndex = Math.max(
        Math.max(sliced.lastIndexOf('。'), sliced.lastIndexOf('！')),
        Math.max(sliced.lastIndexOf('？'), sliced.lastIndexOf('；')));
    if (punctIndex >= 30) {
      return sliced.substring(0, punctIndex + 1);
    }
    return sliced;
  }

  // 把多行文本压缩为单行展示文本。
  private String toSingleLine(String raw) {
    if (raw == null) {
      return "";
    }

    return raw
        .replaceAll("[\\r\\n]+", " ")
        .replaceAll("\\s+", " ")
        .trim();
  }

  // 规范化 AI 服务基础地址。
  private String normalizeBaseUrl(String rawBaseUrl) {
    String value = rawBaseUrl == null || rawBaseUrl.isBlank() ? "https://api.siliconflow.cn/v1" : rawBaseUrl.trim();
    if (value.endsWith("/")) {
      return value.substring(0, value.length() - 1);
    }
    return value;
  }

  private record AssistantPayload(String title, String content, String summary) {
  }
}
