package com.smartlearing.smartlearning.modules.emotion.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.smartlearing.smartlearning.modules.ai.service.AiModelRuntimeConfigService;
import com.smartlearing.smartlearning.modules.emotion.dao.EmotionRecordMapper;
import com.smartlearing.smartlearning.modules.emotion.entity.EmotionRecord;
import com.smartlearing.smartlearning.modules.emotion.param.EmotionAnalyzeRequest;
import com.smartlearing.smartlearning.modules.emotion.service.EmotionService;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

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
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
public class EmotionServiceImpl extends ServiceImpl<EmotionRecordMapper, EmotionRecord> implements EmotionService {

  private static final String SYSTEM_PROMPT = "你是一个擅长中文内容情绪理解的 AI 分析助手。"
      + "请根据用户写下的文章标题和正文，分析其整体情绪状态。"
      + "最终答案必须使用简体中文，并且只返回严格 JSON。";
  private static final Duration DUPLICATE_ANALYSIS_WINDOW = Duration.ofMinutes(20);
  private static final int DEFAULT_TIMEOUT_SECONDS = 120;
  private static final int DEFAULT_RETRY_COUNT = 2;
  private static final int DEFAULT_MAX_TOKENS = 1200;

  private final ObjectMapper objectMapper;
  private final HttpClient httpClient;
  private final AiModelRuntimeConfigService runtimeConfigService;

  public EmotionServiceImpl(
      ObjectMapper objectMapper,
      AiModelRuntimeConfigService runtimeConfigService) {
    this.objectMapper = objectMapper;
    this.httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(12)).build();
    this.runtimeConfigService = runtimeConfigService;
  }

  @Override
  public Map<String, Object> analyzeAndStore(Long userId, EmotionAnalyzeRequest request) {
    if (userId == null || userId <= 0) {
      throw new IllegalArgumentException("用户信息无效");
    }
    if (request == null) {
      throw new IllegalArgumentException("请求体不能为空");
    }

    String title = firstNonBlank(request.getTitle(), "未命名内容");
    String content = normalizeText(request.getContent());
    if (!StringUtils.hasText(content)) {
      throw new IllegalArgumentException("待分析内容不能为空");
    }

    AiModelRuntimeConfigService.RuntimeConfig runtimeConfig = runtimeConfigService.resolveRequired();
    String excerpt = buildExcerpt(content);
    EmotionRecord duplicatedRecord = findRecentDuplicateRecord(userId, request, title, excerpt);
    if (duplicatedRecord != null) {
      return buildRecordMap(
          duplicatedRecord,
          readStringList(duplicatedRecord.getEmotionTagsJson()),
          readStringList(duplicatedRecord.getSuggestionJson())
      );
    }

    EmotionAnalysisResult analysis = analyzeWithAi(runtimeConfig, title, content);
    LocalDateTime now = LocalDateTime.now();

    EmotionRecord record = new EmotionRecord();
    record.setUserId(userId);
    record.setSourceType(firstNonBlank(request.getSourceType(), "article"));
    record.setSourceRefId(request.getSourceRefId());
    record.setTitle(title);
    record.setExcerpt(excerpt);
    record.setEmotionLabel(analysis.emotionLabel());
    record.setPositiveScore(analysis.positiveScore());
    record.setNegativeScore(analysis.negativeScore());
    record.setConfidenceScore(analysis.confidenceScore());
    record.setEmotionTagsJson(writeJson(analysis.tags()));
    record.setSuggestionJson(writeJson(analysis.suggestions()));
    record.setCreateTime(now);
    record.setUpdateTime(now);
    save(record);

    return buildRecordMap(record, analysis.tags(), analysis.suggestions());
  }

  @Override
  public List<Map<String, Object>> listMyRecords(Long userId) {
    if (userId == null || userId <= 0) {
      return Collections.emptyList();
    }

    QueryWrapper<EmotionRecord> queryWrapper = new QueryWrapper<>();
    queryWrapper.eq("user_id", userId)
        .orderByDesc("create_time")
        .orderByDesc("id")
        .last("LIMIT 24");

    List<EmotionRecord> records = list(queryWrapper);
    if (records == null || records.isEmpty()) {
      return Collections.emptyList();
    }

    List<Map<String, Object>> result = new ArrayList<>();
    for (EmotionRecord record : records) {
      result.add(buildRecordMap(record, readStringList(record.getEmotionTagsJson()), readStringList(record.getSuggestionJson())));
    }
    return result;
  }

  private EmotionRecord findRecentDuplicateRecord(Long userId, EmotionAnalyzeRequest request, String title, String excerpt) {
    if (userId == null || userId <= 0) {
      return null;
    }

    QueryWrapper<EmotionRecord> queryWrapper = new QueryWrapper<>();
    queryWrapper.eq("user_id", userId)
        .eq("title", title)
        .eq("excerpt", excerpt)
        .eq("source_type", firstNonBlank(request == null ? null : request.getSourceType(), "article"))
        .orderByDesc("id")
        .last("LIMIT 5");

    Long sourceRefId = request == null ? null : request.getSourceRefId();
    if (sourceRefId == null || sourceRefId <= 0) {
      queryWrapper.isNull("source_ref_id");
    } else {
      queryWrapper.eq("source_ref_id", sourceRefId);
    }

    List<EmotionRecord> records = list(queryWrapper);
    if (records == null || records.isEmpty()) {
      return null;
    }

    LocalDateTime now = LocalDateTime.now();
    for (EmotionRecord record : records) {
      if (record == null || record.getCreateTime() == null) {
        continue;
      }
      Duration gap = Duration.between(record.getCreateTime(), now);
      if (!gap.isNegative() && gap.compareTo(DUPLICATE_ANALYSIS_WINDOW) <= 0) {
        return record;
      }
    }
    return null;
  }

  private EmotionAnalysisResult analyzeWithAi(AiModelRuntimeConfigService.RuntimeConfig runtimeConfig, String title, String content) {
    String prompt = buildEmotionPrompt(title, content);
    String response = requestCompletionWithRetry(runtimeConfig, SYSTEM_PROMPT, prompt);
    return parseEmotionPayload(response, title, content);
  }

  private String buildEmotionPrompt(String title, String content) {
    String normalizedTitle = firstNonBlank(title, "未命名内容");
    String normalizedContent = content.length() > 6000 ? content.substring(0, 6000) : content;

    return """
        请分析以下中文文章内容的情绪状态，并输出 JSON。

        要求：
        1. emotionLabel 只能是简洁的中文情绪结论，例如：积极进取、专注自信、轻度焦虑、理智思考、治愈平静。
        2. positiveScore、negativeScore、confidenceScore 都是 0-100 的整数。
        3. emotionTags 返回 2-4 个中文标签。
        4. suggestions 返回 2-3 条中文建议，适合内容创作者或学习者使用。
        5. 不要输出 JSON 之外的任何解释。

        输出格式：
        {
          "emotionLabel": "积极进取",
          "positiveScore": 78,
          "negativeScore": 22,
          "confidenceScore": 86,
          "emotionTags": ["求知", "热忱", "自信"],
          "suggestions": ["建议 1", "建议 2"]
        }

        标题：
        %s

        正文：
        %s
        """.formatted(normalizedTitle, normalizedContent);
  }

  private EmotionAnalysisResult parseEmotionPayload(String raw, String title, String content) {
    try {
      JsonNode root = objectMapper.readTree(raw);
      String emotionLabel = firstNonBlank(textValue(root, "emotionLabel"), inferEmotionLabelFallback(content), "理智思考");
      int positiveScore = clamp(intValue(root, "positiveScore", 68), 0, 100);
      int negativeScore = clamp(intValue(root, "negativeScore", 26), 0, 100);
      int confidenceScore = clamp(intValue(root, "confidenceScore", 80), 0, 100);
      List<String> tags = trimList(readStringArray(root.get("emotionTags")), 4);
      List<String> suggestions = trimList(readStringArray(root.get("suggestions")), 3);

      if (tags.isEmpty()) {
        tags = inferEmotionTagsFallback(content, positiveScore, negativeScore);
      }
      if (suggestions.isEmpty()) {
        suggestions = inferSuggestionsFallback(title, content, negativeScore);
      }

      return new EmotionAnalysisResult(
          emotionLabel,
          positiveScore,
          negativeScore,
          confidenceScore,
          tags,
          suggestions
      );
    } catch (Exception ex) {
      return new EmotionAnalysisResult(
          inferEmotionLabelFallback(content),
          68,
          26,
          72,
          inferEmotionTagsFallback(content, 68, 26),
          inferSuggestionsFallback(title, content, 26)
      );
    }
  }

  private String requestCompletionWithRetry(AiModelRuntimeConfigService.RuntimeConfig runtimeConfig,
                                            String systemPrompt,
                                            String userPrompt) {
    RuntimeException last = null;
    int attempts = Math.max(1, runtimeConfig.retryCount() + 1);
    for (int attempt = 1; attempt <= attempts; attempt++) {
      try {
        return requestCompletion(runtimeConfig, systemPrompt, userPrompt);
      } catch (RuntimeException ex) {
        last = ex;
      }
    }
    throw last == null ? new IllegalStateException("情绪分析请求失败") : last;
  }

  private String requestCompletion(AiModelRuntimeConfigService.RuntimeConfig runtimeConfig,
                                   String systemPrompt,
                                   String userPrompt) {
    try {
      ObjectNode payload = objectMapper.createObjectNode();
      payload.put("model", runtimeConfig.model());
      payload.put("temperature", runtimeConfig.temperature());
      payload.put("max_tokens", Math.max(400, Math.min(runtimeConfig.maxTokens(), 1600)));

      ArrayNode messages = payload.putArray("messages");
      ObjectNode systemMessage = messages.addObject();
      systemMessage.put("role", "system");
      systemMessage.put("content", systemPrompt);
      ObjectNode userMessage = messages.addObject();
      userMessage.put("role", "user");
      userMessage.put("content", userPrompt);

      HttpRequest request = HttpRequest.newBuilder()
          .uri(URI.create(runtimeConfig.baseUrl() + "/chat/completions"))
          .timeout(Duration.ofSeconds(Math.max(30, Math.min(runtimeConfig.timeoutSeconds(), 240))))
          .header("Authorization", "Bearer " + runtimeConfig.apiKey())
          .header("Content-Type", "application/json")
          .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(payload), StandardCharsets.UTF_8))
          .build();

      HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
      if (response.statusCode() >= 400) {
        throw new IllegalStateException("情绪分析调用失败：" + response.statusCode());
      }

      JsonNode root = objectMapper.readTree(response.body());
      JsonNode contentNode = root.path("choices").path(0).path("message").path("content");
      String result = contentNode.isMissingNode() ? "" : contentNode.asText("");
      if (!StringUtils.hasText(result)) {
        throw new IllegalStateException("情绪分析接口未返回有效内容");
      }
      return stripMarkdownCodeFence(result);
    } catch (HttpTimeoutException ex) {
      throw new IllegalStateException("情绪分析请求超时，请稍后重试", ex);
    } catch (ConnectException ex) {
      throw new IllegalStateException("情绪分析服务连接失败，请检查模型服务地址", ex);
    } catch (IOException | InterruptedException ex) {
      if (ex instanceof InterruptedException) {
        Thread.currentThread().interrupt();
      }
      throw new IllegalStateException("情绪分析服务调用失败，请稍后重试", ex);
    }
  }

  private Map<String, Object> buildRecordMap(EmotionRecord record, List<String> tags, List<String> suggestions) {
    LinkedHashMap<String, Object> payload = new LinkedHashMap<>();
    payload.put("recordId", record.getId());
    payload.put("title", record.getTitle());
    payload.put("excerpt", record.getExcerpt());
    payload.put("emotionLabel", record.getEmotionLabel());
    payload.put("dominantEmotion", record.getEmotionLabel());
    payload.put("positiveScore", record.getPositiveScore() == null ? 0 : record.getPositiveScore());
    payload.put("negativeScore", record.getNegativeScore() == null ? 0 : record.getNegativeScore());
    payload.put("confidenceScore", record.getConfidenceScore() == null ? 0 : record.getConfidenceScore());
    payload.put("emotionScore", record.getPositiveScore() == null ? 0 : record.getPositiveScore());
    payload.put("emotionTags", tags == null ? Collections.emptyList() : tags);
    payload.put("suggestions", suggestions == null ? Collections.emptyList() : suggestions);
    payload.put("sourceType", firstNonBlank(record.getSourceType(), "article"));
    payload.put("sourceRefId", record.getSourceRefId());
    payload.put("createdAt", record.getCreateTime());
    payload.put("createdAtLabel", formatRelativeTime(record.getCreateTime()));
    payload.put("icon", resolveIcon(record.getEmotionLabel()));
    payload.put("tone", resolveTone(record.getEmotionLabel()));
    return payload;
  }

  private List<String> readStringList(String rawJson) {
    if (!StringUtils.hasText(rawJson)) {
      return Collections.emptyList();
    }
    try {
      return objectMapper.readValue(rawJson, new TypeReference<List<String>>() {
      });
    } catch (Exception ignored) {
      return Collections.emptyList();
    }
  }

  private String writeJson(Object payload) {
    try {
      return objectMapper.writeValueAsString(payload);
    } catch (Exception ignored) {
      return "[]";
    }
  }

  private List<String> readStringArray(JsonNode node) {
    if (node == null || !node.isArray()) {
      return Collections.emptyList();
    }
    List<String> values = new ArrayList<>();
    for (JsonNode item : node) {
      String text = item == null ? "" : item.asText("").trim();
      if (!text.isEmpty()) {
        values.add(text);
      }
    }
    return values;
  }

  private String textValue(JsonNode root, String field) {
    if (root == null || field == null) {
      return "";
    }
    JsonNode node = root.get(field);
    return node == null ? "" : node.asText("").trim();
  }

  private int intValue(JsonNode root, String field, int fallback) {
    if (root == null || field == null) {
      return fallback;
    }
    JsonNode node = root.get(field);
    if (node == null || node.isNull()) {
      return fallback;
    }
    if (node.isInt() || node.isLong()) {
      return node.asInt();
    }
    try {
      return Integer.parseInt(node.asText(String.valueOf(fallback)).trim());
    } catch (Exception ignored) {
      return fallback;
    }
  }

  private List<String> trimList(List<String> source, int maxSize) {
    if (source == null || source.isEmpty()) {
      return Collections.emptyList();
    }
    List<String> unique = new ArrayList<>();
    for (String item : source) {
      String normalized = normalizeText(item);
      if (StringUtils.hasText(normalized) && !unique.contains(normalized)) {
        unique.add(normalized);
      }
    }
    if (unique.size() <= maxSize) {
      return unique;
    }
    return unique.subList(0, maxSize);
  }

  private String buildExcerpt(String content) {
    String text = normalizeText(content);
    if (text.length() <= 96) {
      return text;
    }
    return text.substring(0, 96) + "...";
  }

  private String resolveIcon(String emotionLabel) {
    String normalized = firstNonBlank(emotionLabel, "理智思考");
    if (normalized.contains("焦虑") || normalized.contains("压力")) {
      return "sentiment_dissatisfied";
    }
    if (normalized.contains("治愈") || normalized.contains("平静")) {
      return "eco";
    }
    if (normalized.contains("积极")) {
      return "sentiment_very_satisfied";
    }
    if (normalized.contains("自信") || normalized.contains("专注")) {
      return "sentiment_satisfied";
    }
    return "sentiment_neutral";
  }

  private String resolveTone(String emotionLabel) {
    String normalized = firstNonBlank(emotionLabel, "理智思考");
    if (normalized.contains("焦虑") || normalized.contains("压力")) {
      return "orange";
    }
    if (normalized.contains("治愈") || normalized.contains("平静")) {
      return "green";
    }
    if (normalized.contains("积极") || normalized.contains("自信") || normalized.contains("专注")) {
      return "blue";
    }
    return "slate";
  }

  private String formatRelativeTime(LocalDateTime time) {
    if (time == null) {
      return "刚刚";
    }
    Duration duration = Duration.between(time, LocalDateTime.now());
    long minutes = Math.max(1, duration.toMinutes());
    if (minutes < 60) {
      return minutes + " 分钟前";
    }
    long hours = duration.toHours();
    if (hours < 24) {
      return hours + " 小时前";
    }
    long days = duration.toDays();
    return days + " 天前";
  }

  private int clamp(int value, int min, int max) {
    return Math.max(min, Math.min(max, value));
  }

  private String normalizeText(String text) {
    return text == null ? "" : text.trim();
  }

  private String firstNonBlank(String... values) {
    if (values == null) {
      return "";
    }
    for (String value : values) {
      if (StringUtils.hasText(value)) {
        return value.trim();
      }
    }
    return "";
  }

  private String stripMarkdownCodeFence(String raw) {
    String text = normalizeText(raw);
    if (text.startsWith("```")) {
      int firstLineBreak = text.indexOf('\n');
      if (firstLineBreak >= 0) {
        text = text.substring(firstLineBreak + 1);
      }
    }
    if (text.endsWith("```")) {
      text = text.substring(0, text.length() - 3).trim();
    }
    return text.trim();
  }

  private String inferEmotionLabelFallback(String content) {
    String normalized = normalizeText(content).toLowerCase(Locale.ROOT);
    if (normalized.contains("焦虑") || normalized.contains("压力") || normalized.contains("迷茫")) {
      return "轻度焦虑";
    }
    if (normalized.contains("平静") || normalized.contains("治愈") || normalized.contains("稳定")) {
      return "治愈平静";
    }
    if (normalized.contains("自信") || normalized.contains("专注")) {
      return "专注自信";
    }
    if (normalized.contains("突破") || normalized.contains("成长") || normalized.contains("热爱")) {
      return "积极进取";
    }
    return "理智思考";
  }

  private List<String> inferEmotionTagsFallback(String content, int positiveScore, int negativeScore) {
    List<String> tags = new ArrayList<>();
    String normalized = normalizeText(content);
    if (normalized.contains("学习") || normalized.contains("探索") || normalized.contains("研究")) {
      tags.add("求知");
    }
    if (normalized.contains("复盘") || normalized.contains("反思")) {
      tags.add("反思");
    }
    if (normalized.contains("专注") || positiveScore >= 72) {
      tags.add("自信");
    }
    if (negativeScore >= 50) {
      tags.add("压力");
    }
    if (tags.isEmpty()) {
      tags.add("稳定");
    }
    return trimList(tags, 4);
  }

  private List<String> inferSuggestionsFallback(String title, String content, int negativeScore) {
    List<String> suggestions = new ArrayList<>();
    if (negativeScore >= 50) {
      suggestions.add("把当前任务拆成更小的验证动作，先稳定节奏，再继续推进。");
    }
    if (content.length() >= 180) {
      suggestions.add("正文信息量较大，建议分段表达，让情绪变化与观点转折更清晰。");
    }
    if (normalizeText(title).length() < 10) {
      suggestions.add("标题可以补充更明确的场景和结果，让情绪状态更容易被读者理解。");
    }
    if (suggestions.isEmpty()) {
      suggestions.add("整体表达较稳定，可以继续保留复盘节奏，把关键情绪转折写得更具体。");
    }
    return trimList(suggestions, 3);
  }

  private record EmotionAnalysisResult(String emotionLabel, int positiveScore, int negativeScore,
                                       int confidenceScore, List<String> tags, List<String> suggestions) {
  }
}
