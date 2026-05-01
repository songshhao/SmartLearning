package com.smartlearing.smartlearning.modules.user.service.impl;

import com.smartlearing.smartlearning.modules.user.service.LearningPlanService;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.smartlearing.smartlearning.modules.ai.service.AiModelRuntimeConfigService;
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
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Pattern;
/**
 * 文件说明：LearningPlan 服务实现，落地 用户模块的核心业务逻辑。
 */

@Service
public class LearningPlanServiceImpl implements LearningPlanService {

  private static final int MAX_SOURCE_CONTENT_LENGTH = 6000;
  private static final int QUIZ_CONTENT_SOFT_LIMIT = 3500;
  private static final int MIN_QUIZ_QUESTION_COUNT = 3;
  private static final int MAX_QUIZ_QUESTION_COUNT = 10;
  private static final int MAX_WEEKLY_GOAL_LENGTH = 300;
  private static final int MIN_DAILY_MINUTES = 30;
  private static final int MAX_DAILY_MINUTES = 360;
  private static final int DEFAULT_TIMEOUT_SECONDS = 120;
  private static final int DEFAULT_RETRY_COUNT = 2;
  private static final int DEFAULT_MAX_TOKENS = 1200;
  private static final String SYSTEM_PROMPT = "你是一个面向中文学习场景的 AI 助教。"
      + "请默认使用简体中文输出。"
      + "除代码、命令、缩写或专有名词外，不要使用英文小节标题。"
      + "输出内容需结构清晰，适合 Markdown 展示。";
  private static final String CHINESE_REWRITE_SYSTEM_PROMPT = "请把输入内容完整改写为自然、准确的简体中文 Markdown，保留原有结构、列表与关键信息，并把英文小节标题改成中文。";

  private final ObjectMapper objectMapper;
  private final HttpClient httpClient;
  private final AiModelRuntimeConfigService runtimeConfigService;
  private final AiModelRuntimeConfigService.RuntimeConfig fallbackConfig;
  public LearningPlanServiceImpl(
      ObjectMapper objectMapper,
      AiModelRuntimeConfigService runtimeConfigService,
      @Value("${siliconflow.api-key:}") String apiKey,
      @Value("${siliconflow.base-url:https://api.siliconflow.cn/v1}") String baseUrl,
      @Value("${siliconflow.model:Pro/zai-org/GLM-4.7}") String model,
      @Value("${siliconflow.request-timeout-seconds:120}") Integer timeoutSeconds,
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
        model == null || model.isBlank() ? "Pro/zai-org/GLM-4.7" : model.trim(),
        timeoutSeconds == null ? DEFAULT_TIMEOUT_SECONDS : Math.max(30, Math.min(timeoutSeconds, 240)),
        retryCount == null ? DEFAULT_RETRY_COUNT : Math.max(0, Math.min(retryCount, 3)),
        maxTokens == null ? DEFAULT_MAX_TOKENS : Math.max(600, Math.min(maxTokens, 2000)),
        0.4D);
  }

  public Map<String, Object> generateLearningPlan(String major) {
    String normalizedMajor = major == null ? "" : major.trim();
    if (normalizedMajor.isEmpty()) {
      throw new IllegalArgumentException("专业方向不能为空");
    }
    if (normalizedMajor.length() > 80) {
      throw new IllegalArgumentException("专业方向长度不能超过 80 个字符");
    }
    AiModelRuntimeConfigService.RuntimeConfig runtimeConfig = resolveRuntimeConfig();
    ensureApiKey(runtimeConfig);

    String plan = requestCompletionWithRetry(runtimeConfig, SYSTEM_PROMPT, buildLearningPlanPrompt(normalizedMajor));
    if (isMostlyEnglish(plan)) {
      plan = rewriteToChinese(runtimeConfig, plan);
    }
    plan = normalizeLearningPlanMarkdown(plan);

    Map<String, Object> result = new HashMap<>();
    result.put("major", normalizedMajor);
    result.put("plan", plan);
    result.put("model", runtimeConfig.model());
    result.put("generatedAt", LocalDateTime.now().toString());
    return result;
  }

  public Map<String, Object> generateStudyCard(String title, String content) {
    String normalizedTitle = title == null ? "" : title.trim();
    String normalizedContent = content == null ? "" : content.trim();

    if (normalizedContent.isEmpty()) {
      throw new IllegalArgumentException("学习内容不能为空");
    }
    if (normalizedContent.length() > MAX_SOURCE_CONTENT_LENGTH) {
      throw new IllegalArgumentException("学习内容长度不能超过 " + MAX_SOURCE_CONTENT_LENGTH + " 个字符");
    }
    if (normalizedTitle.length() > 80) {
      throw new IllegalArgumentException("标题长度不能超过 80 个字符");
    }
    AiModelRuntimeConfigService.RuntimeConfig runtimeConfig = resolveRuntimeConfig();
    ensureApiKey(runtimeConfig);

    String card = requestCompletionWithRetry(runtimeConfig, SYSTEM_PROMPT, buildStudyCardPrompt(normalizedTitle, normalizedContent));
    if (isMostlyEnglish(card)) {
      card = rewriteToChinese(runtimeConfig, card);
    }
    card = normalizeStudyCardMarkdown(card);

    Map<String, Object> result = new HashMap<>();
    result.put("title", normalizedTitle);
    result.put("card", card);
    result.put("sourceLength", normalizedContent.length());
    result.put("model", runtimeConfig.model());
    result.put("generatedAt", LocalDateTime.now().toString());
    return result;
  }

  public Map<String, Object> generateQuiz(String title, String content, Integer questionCount) {
    String normalizedTitle = title == null ? "" : title.trim();
    String normalizedContent = content == null ? "" : content.trim();
    int normalizedQuestionCount = normalizeQuestionCount(questionCount);

    if (normalizedContent.isEmpty()) {
      throw new IllegalArgumentException("学习内容不能为空");
    }
    if (normalizedContent.length() > MAX_SOURCE_CONTENT_LENGTH) {
      throw new IllegalArgumentException("学习内容长度不能超过 " + MAX_SOURCE_CONTENT_LENGTH + " 个字符");
    }
    if (normalizedTitle.length() > 80) {
      throw new IllegalArgumentException("标题长度不能超过 80 个字符");
    }
    AiModelRuntimeConfigService.RuntimeConfig runtimeConfig = resolveRuntimeConfig();
    ensureApiKey(runtimeConfig);

    String effectiveContent = trimContentForModel(normalizedContent, QUIZ_CONTENT_SOFT_LIMIT);
    String quiz = requestCompletionWithRetry(
        runtimeConfig,
        SYSTEM_PROMPT,
        buildQuizPrompt(normalizedTitle, effectiveContent, normalizedQuestionCount));
    if (isMostlyEnglish(quiz)) {
      quiz = rewriteToChinese(runtimeConfig, quiz);
    }
    quiz = normalizeQuizMarkdown(quiz);

    Map<String, Object> result = new HashMap<>();
    result.put("title", normalizedTitle);
    result.put("quiz", quiz);
    result.put("questionCount", normalizedQuestionCount);
    result.put("sourceLength", normalizedContent.length());
    result.put("usedSourceLength", effectiveContent.length());
    result.put("model", runtimeConfig.model());
    result.put("generatedAt", LocalDateTime.now().toString());
    return result;
  }

  public Map<String, Object> generateWeeklyPlan(String title, String goal, String context, Integer dailyMinutes) {
    String normalizedTitle = title == null ? "" : title.trim();
    String normalizedGoal = goal == null ? "" : goal.trim();
    String normalizedContext = context == null ? "" : context.trim();
    int normalizedDailyMinutes = normalizeDailyMinutes(dailyMinutes);

    if (normalizedGoal.isEmpty()) {
      throw new IllegalArgumentException("学习目标不能为空");
    }
    if (normalizedGoal.length() > MAX_WEEKLY_GOAL_LENGTH) {
      throw new IllegalArgumentException("学习目标长度不能超过 " + MAX_WEEKLY_GOAL_LENGTH + " 个字符");
    }
    if (normalizedContext.length() > MAX_SOURCE_CONTENT_LENGTH) {
      throw new IllegalArgumentException("背景内容长度不能超过 " + MAX_SOURCE_CONTENT_LENGTH + " 个字符");
    }
    if (normalizedTitle.length() > 80) {
      throw new IllegalArgumentException("标题长度不能超过 80 个字符");
    }
    AiModelRuntimeConfigService.RuntimeConfig runtimeConfig = resolveRuntimeConfig();
    ensureApiKey(runtimeConfig);

    String weeklyPlan = requestCompletionWithRetry(
        runtimeConfig,
        SYSTEM_PROMPT,
        buildWeeklyPlanPrompt(normalizedTitle, normalizedGoal, normalizedContext, normalizedDailyMinutes));
    if (isMostlyEnglish(weeklyPlan)) {
      weeklyPlan = rewriteToChinese(runtimeConfig, weeklyPlan);
    }
    weeklyPlan = normalizeWeeklyPlanMarkdown(weeklyPlan);

    Map<String, Object> result = new HashMap<>();
    result.put("title", normalizedTitle);
    result.put("goal", normalizedGoal);
    result.put("weeklyPlan", weeklyPlan);
    result.put("dailyMinutes", normalizedDailyMinutes);
    result.put("model", runtimeConfig.model());
    result.put("generatedAt", LocalDateTime.now().toString());
    return result;
  }

  private AiModelRuntimeConfigService.RuntimeConfig resolveRuntimeConfig() {
    return runtimeConfigService.resolveRequired();
  }

  private void ensureApiKey(AiModelRuntimeConfigService.RuntimeConfig runtimeConfig) {
    if (runtimeConfig.apiKey().isEmpty()) {
      throw new IllegalArgumentException(runtimeConfigService.requiredConfigMessage() + "：缺少 API Key");
    }
  }

  private String requestCompletionWithRetry(AiModelRuntimeConfigService.RuntimeConfig runtimeConfig, String systemPrompt, String userPrompt) {
    RuntimeException last = null;
    for (int attempt = 0; attempt <= runtimeConfig.retryCount(); attempt++) {
      try {
        int attemptMaxTokens = Math.max(600, runtimeConfig.maxTokens() - attempt * 200);
        return requestCompletion(runtimeConfig, systemPrompt, userPrompt, attemptMaxTokens);
      } catch (RuntimeException ex) {
        last = ex;
        if (!isRetryable(ex) || attempt == runtimeConfig.retryCount()) {
          throw ex;
        }
      }
    }
    throw last == null ? new RuntimeException("AI 服务请求失败") : last;
  }

  // 判断异常是否属于可重试类型，避免对明确的参数错误重复请求。
  private boolean isRetryable(RuntimeException ex) {
    Throwable cause = ex.getCause();
    if (cause instanceof HttpTimeoutException || cause instanceof ConnectException) {
      return true;
    }
    String msg = ex.getMessage();
    if (msg == null) {
      return false;
    }
    String lower = msg.toLowerCase();
    return lower.contains("timeout")
        || lower.contains("timed out")
        || lower.contains("connection")
        || lower.contains("status 429")
        || lower.contains("status 50");
  }

  // 组装 SiliconFlow 请求体并发起对话补全调用，返回模型原始正文。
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

      return extractContent(response.body());
    } catch (HttpTimeoutException e) {
      throw new RuntimeException("SiliconFlow 请求超时，请稍后重试", e);
    } catch (ConnectException e) {
      throw new RuntimeException("SiliconFlow 网络连接失败，请稍后重试", e);
    } catch (IOException e) {
      throw new RuntimeException("SiliconFlow 网络异常，请稍后重试", e);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new RuntimeException("SiliconFlow 请求被中断", e);
    }
  }

  private String extractContent(String responseBody) throws IOException {
    JsonNode root = objectMapper.readTree(responseBody);
    JsonNode choices = root.path("choices");
    if (!choices.isArray() || choices.isEmpty()) {
      throw new RuntimeException("AI 服务返回空结果");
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
      String reasoningContent = messageNode.path("reasoning_content").asText("").trim();
      if (!reasoningContent.isEmpty()) {
        content = reasoningContent;
      }
    }

    if (content.isEmpty()) {
      throw new RuntimeException("AI 服务返回空内容");
    }

    return content;
  }

  private String rewriteToChinese(AiModelRuntimeConfigService.RuntimeConfig runtimeConfig, String sourceContent) {
    String userPrompt = "请将以下内容完整改写为简体中文 Markdown，保留原有结构、列表与关键信息，并把英文小节标题改为中文：\n\n" + sourceContent;
    return requestCompletionWithRetry(runtimeConfig, CHINESE_REWRITE_SYSTEM_PROMPT, userPrompt);
  }

  private String buildLearningPlanPrompt(String major) {
    return "请为以下专业方向制定 12 个月的系统学习路线图。\n"
        + "请只输出简体中文 Markdown。\n"
        + "内容需覆盖阶段目标、核心知识、实践建议、资源建议与复盘节奏。\n"
        + "可使用的小节标题：## 年度路线图、## 阶段目标、## 月度安排、## 执行建议。\n"
        + "专业方向：" + major;
  }

  private String buildStudyCardPrompt(String title, String content) {
    StringBuilder prompt = new StringBuilder();
    prompt.append("请基于以下学习材料生成一份便于复习的学习卡片，只输出简体中文 Markdown。\n");
    if (!title.isBlank()) {
      prompt.append("标题：").append(title).append("\n");
    }
    prompt.append("学习材料：\n").append(content).append("\n\n");
    prompt.append("请严格使用以下中文小节标题，不要输出英文标题：\n");
    prompt.append("## 一句话总结\n");
    prompt.append("## 核心概念\n");
    prompt.append("## 行动清单\n");
    prompt.append("## 自测问题\n");
    prompt.append("行动清单请给出可执行步骤，自测问题请给出 3 到 5 道题。");
    return prompt.toString();
  }

  private String buildQuizPrompt(String title, String content, int questionCount) {
    StringBuilder prompt = new StringBuilder();
    prompt.append("请基于以下学习材料生成一份练习题，只输出简体中文 Markdown。\n");
    if (!title.isBlank()) {
      prompt.append("标题：").append(title).append("\n");
    }
    prompt.append("题目数量：").append(questionCount).append("\n");
    prompt.append("学习材料：\n").append(content).append("\n\n");
    prompt.append("请严格使用以下中文小节标题，不要输出英文标题：\n");
    prompt.append("## 题目\n");
    prompt.append("每道题请提供 A/B/C/D 四个选项。\n");
    prompt.append("## 参考答案\n");
    prompt.append("## 解析\n");
    prompt.append("题目需覆盖核心知识点，难度适中。");
    return prompt.toString();
  }

  private String buildWeeklyPlanPrompt(String title, String goal, String context, int dailyMinutes) {
    StringBuilder prompt = new StringBuilder();
    prompt.append("请根据以下信息生成一份可执行的一周学习计划，只输出简体中文 Markdown。\n");
    if (!title.isBlank()) {
      prompt.append("主题：").append(title).append("\n");
    }
    prompt.append("学习目标：").append(goal).append("\n");
    if (!context.isBlank()) {
      prompt.append("补充背景：\n").append(context).append("\n");
    }
    prompt.append("每日可投入时长：").append(dailyMinutes).append(" 分钟\n");
    prompt.append("请严格使用以下中文小节标题，不要输出英文标题：\n");
    prompt.append("## 本周目标\n");
    prompt.append("## 每日安排\n");
    prompt.append("## 执行建议\n");
    prompt.append("## 复盘检查\n");
    prompt.append("每日安排请按周一到周日展开，任务需具体可执行。");
    return prompt.toString();
  }
  private String normalizeLearningPlanMarkdown(String markdown) {
    return normalizeKnownSectionHeadings(markdown, new String[][] {
        {"Yearly roadmap", "年度路线图"},
        {"Annual roadmap", "年度路线图"},
        {"Phase goals", "阶段目标"},
        {"Monthly plan", "月度安排"},
        {"Suggestions", "执行建议"}
    });
  }

  private String normalizeStudyCardMarkdown(String markdown) {
    return normalizeKnownSectionHeadings(markdown, new String[][] {
        {"One-line summary", "一句话总结"},
        {"Summary", "一句话总结"},
        {"Core concepts", "核心概念"},
        {"Key concepts", "核心概念"},
        {"Action list", "行动清单"},
        {"Action items", "行动清单"},
        {"Practice tasks", "行动清单"},
        {"Self-check questions", "自测问题"},
        {"Self check questions", "自测问题"},
        {"Review questions", "自测问题"}
    });
  }

  private String normalizeQuizMarkdown(String markdown) {
    return normalizeKnownSectionHeadings(markdown, new String[][] {
        {"Questions", "题目"},
        {"Question list", "题目"},
        {"Quiz", "题目"},
        {"Answers", "参考答案"},
        {"Answer key", "参考答案"},
        {"Explanations", "解析"},
        {"Explanation", "解析"},
        {"Analysis", "解析"}
    });
  }

  private String normalizeWeeklyPlanMarkdown(String markdown) {
    return normalizeKnownSectionHeadings(markdown, new String[][] {
        {"Weekly plan", "周计划"},
        {"Weekly schedule", "周计划"},
        {"Weekly goals", "本周目标"},
        {"Goals", "本周目标"},
        {"Daily plan", "每日安排"},
        {"Daily schedule", "每日安排"},
        {"Suggestions", "执行建议"},
        {"Tips", "执行建议"},
        {"Checklist", "复盘检查"},
        {"Review checklist", "复盘检查"}
    });
  }

  private String normalizeKnownSectionHeadings(String markdown, String[][] mappings) {
    if (markdown == null || markdown.isBlank()) {
      return markdown == null ? "" : markdown;
    }
    String normalized = markdown.replace("\r\n", "\n").trim();
    for (String[] mapping : mappings) {
      normalized = normalized.replaceAll(
          "(?im)^\\s*(?:#{1,6}\\s*)?" + Pattern.quote(mapping[0]) + "\\s*[:：]?\\s*$",
          "## " + mapping[1]);
    }
    return normalized;
  }

  private int normalizeQuestionCount(Integer questionCount) {
    if (questionCount == null) {
      return 5;
    }
    if (questionCount < MIN_QUIZ_QUESTION_COUNT) {
      return MIN_QUIZ_QUESTION_COUNT;
    }
    if (questionCount > MAX_QUIZ_QUESTION_COUNT) {
      return MAX_QUIZ_QUESTION_COUNT;
    }
    return questionCount;
  }

  // 把每日学习时长收敛到合理范围，保证生成计划更可执行。
  private int normalizeDailyMinutes(Integer dailyMinutes) {
    if (dailyMinutes == null) {
      return 120;
    }
    if (dailyMinutes < MIN_DAILY_MINUTES) {
      return MIN_DAILY_MINUTES;
    }
    if (dailyMinutes > MAX_DAILY_MINUTES) {
      return MAX_DAILY_MINUTES;
    }
    return dailyMinutes;
  }

  // 在不改变核心语义的前提下截断超长上下文，避免模型输入过大。
  private String trimContentForModel(String content, int softLimit) {
    if (content == null) {
      return "";
    }
    if (content.length() <= softLimit) {
      return content;
    }
    return content.substring(0, softLimit);
  }

  // 粗略判断模型结果是否以英文为主，用于决定是否触发中文改写。
  private boolean isMostlyEnglish(String text) {
    if (text == null || text.isBlank()) {
      return false;
    }

    int englishLetters = 0;
    int chineseChars = 0;
    for (int i = 0; i < text.length(); i++) {
      char ch = text.charAt(i);
      if ((ch >= 'A' && ch <= 'Z') || (ch >= 'a' && ch <= 'z')) {
        englishLetters++;
      } else if (ch >= '一' && ch <= '鿿') {
        chineseChars++;
      }
    }
    return englishLetters >= 80 && englishLetters > chineseChars * 2;
  }

  private String resolveErrorMessage(String responseBody, int statusCode) {
    try {
      JsonNode root = objectMapper.readTree(responseBody);
      String message = root.path("error").path("message").asText("").trim();
      if (!message.isEmpty()) {
        return "AI 服务返回错误（" + statusCode + "）：" + message;
      }
    } catch (Exception ignored) {
      // ignore parse error
    }
    return "AI 服务请求失败，状态码：" + statusCode;
  }

  // 规范化模型服务地址，去掉尾部斜杠并补齐默认值。
  private String normalizeBaseUrl(String rawBaseUrl) {
    String value = rawBaseUrl == null || rawBaseUrl.isBlank() ? "https://api.siliconflow.cn/v1" : rawBaseUrl.trim();
    if (value.endsWith("/")) {
      return value.substring(0, value.length() - 1);
    }
    return value;
  }
}
