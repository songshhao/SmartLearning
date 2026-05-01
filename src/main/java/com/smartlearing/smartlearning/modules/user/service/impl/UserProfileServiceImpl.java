package com.smartlearing.smartlearning.modules.user.service.impl;

import com.smartlearing.smartlearning.modules.user.service.UserProfileService;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.smartlearing.smartlearning.modules.article.entity.Article;
import com.smartlearing.smartlearning.modules.article.entity.UserEvent;
import com.smartlearing.smartlearning.modules.article.dao.ArticleLikeMapper;
import com.smartlearing.smartlearning.modules.article.dao.ArticleMapper;
import com.smartlearing.smartlearning.modules.article.dao.UserEventMapper;
import com.smartlearing.smartlearning.modules.user.entity.User;
import com.smartlearing.smartlearning.modules.user.dao.UserMapper;
import org.springframework.stereotype.Service;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.TemporalAdjusters;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.ArrayList;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
/**
 * 文件说明：UserProfile 服务实现，落地 用户模块的核心业务逻辑。
 */

@Service
public class UserProfileServiceImpl implements UserProfileService {

  private static final Pattern USERNAME_PATTERN = Pattern.compile("^[A-Za-z0-9_]{6,15}$");

  private final UserMapper userMapper;
  private final ArticleMapper articleMapper;
  private final ArticleLikeMapper articleLikeMapper;
  private final UserEventMapper userEventMapper;
  public UserProfileServiceImpl(UserMapper userMapper,
      ArticleMapper articleMapper,
      ArticleLikeMapper articleLikeMapper,
      UserEventMapper userEventMapper) {
    this.userMapper = userMapper;
    this.articleMapper = articleMapper;
    this.articleLikeMapper = articleLikeMapper;
    this.userEventMapper = userEventMapper;
  }

  // 校验用户名格式与唯一性后，更新当前用户的智学账号。
  public void updateUsername(String subjectUserId, String newUsername) {
    if (newUsername == null || !USERNAME_PATTERN.matcher(newUsername).matches()) {
      throw new IllegalArgumentException("用户名需为 6-15 位字母、数字或下划线");
    }

    Long userId;
    try {
      userId = Long.parseLong(subjectUserId);
    } catch (NumberFormatException e) {
      throw new RuntimeException("用户不存在或已被禁用");
    }

    User me = userMapper.selectById(userId);
    if (me == null) {
      throw new RuntimeException("用户不存在或已被禁用");
    }

    if (newUsername.equals(me.getUsername())) {
      return;
    }

    LocalDateTime last = me.getUsernameLastModifiedAt();
    if (last != null) {
      Duration d = Duration.between(last, LocalDateTime.now());
      if (d.toDays() < 365) {
        long remain = 365 - d.toDays();
        throw new IllegalArgumentException("用户名一年只能修改一次，请于 " + remain + " 天后再试");
      }
    }

    User existed = userMapper.findByUsername(newUsername);
    if (existed != null) {
      throw new IllegalArgumentException("用户名已被占用");
    }

    me.setUsername(newUsername);
    me.setUsernameLastModifiedAt(LocalDateTime.now());
    userMapper.updateById(me);
  }

  // 校验昵称长度与可用性后，更新用户昵称字段。
  public void updateNickname(String subjectUserId, String newNickname) {
    if (newNickname == null || newNickname.isBlank()) {
      throw new IllegalArgumentException("昵称不能为空");
    }
    if (newNickname.length() > 30) {
      throw new IllegalArgumentException("昵称长度不能超过 30 个字符");
    }

    Long userId;
    try {
      userId = Long.parseLong(subjectUserId);
    } catch (NumberFormatException e) {
      throw new RuntimeException("用户不存在或已被禁用");
    }

    User me = userMapper.selectById(userId);
    if (me == null) {
      throw new RuntimeException("用户不存在或已被禁用");
    }

    if (newNickname.equals(me.getNickname())) {
      return;
    }

    LocalDateTime last = me.getNicknameLastModifiedAt();
    if (last != null) {
      Duration d = Duration.between(last, LocalDateTime.now());
      if (d.toDays() < 7) {
        long remain = 7 - d.toDays();
        throw new IllegalArgumentException("昵称 7 天内只能修改一次，请于 " + remain + " 天后再试");
      }
    }

    me.setNickname(newNickname);
    me.setNicknameLastModifiedAt(LocalDateTime.now());
    userMapper.updateById(me);
  }

  // 按请求内容更新允许编辑的资料字段，并对性别、生日等做格式校验。
  public void updateEditableProfile(String subjectUserId,
      com.smartlearing.smartlearning.modules.user.param.UserProfileUpdateRequest req) {
    Long userId;
    try {
      userId = Long.parseLong(subjectUserId);
    } catch (NumberFormatException e) {
      throw new RuntimeException("用户不存在或已被禁用");
    }

    User me = userMapper.selectById(userId);
    if (me == null) {
      throw new RuntimeException("用户不存在或已被禁用");
    }

    if (req.getBio() != null) {
      String bio = req.getBio().trim();
      if (bio.length() > 100) {
        throw new IllegalArgumentException("简介长度不能超过 100 个字符");
      }
      me.setBio(bio);
    }

    if (req.getAvatar() != null)
      me.setAvatar(req.getAvatar());
    if (req.getBackgroundImage() != null)
      me.setBackgroundImage(req.getBackgroundImage());

    if (req.getGender() != null) {
      String g = req.getGender();
      if (!("male".equalsIgnoreCase(g) || "female".equalsIgnoreCase(g) || "unknown".equalsIgnoreCase(g))) {
        throw new IllegalArgumentException("性别参数不合法");
      }
      me.setGender(g.toLowerCase());
    }

    if (req.getBirthday() != null && !req.getBirthday().isBlank()) {
      try {
        me.setBirthday(java.time.LocalDate.parse(req.getBirthday()));
      } catch (Exception e) {
        throw new IllegalArgumentException("生日格式需为 yyyy-MM-dd");
      }
    }

    if (req.getCountry() != null)
      me.setCountry(req.getCountry());
    if (req.getProvince() != null)
      me.setProvince(req.getProvince());
    if (req.getCity() != null)
      me.setCity(req.getCity());
    if (req.getDistrict() != null)
      me.setDistrict(req.getDistrict());
    if (req.getOccupation() != null)
      me.setOccupation(req.getOccupation());
    if (req.getSchool() != null)
      me.setSchool(req.getSchool());

    userMapper.updateById(me);
  }

  // 汇总本周发文、阅读、专注时长与获赞数据，生成个人学习周报。
  public Map<String, Object> getWeeklyReport(String subjectUserId) {
    Long userId;
    try {
      userId = Long.parseLong(subjectUserId);
    } catch (NumberFormatException e) {
      throw new RuntimeException("User not found");
    }

    LocalDateTime now = LocalDateTime.now();
    LocalDate startDate = now.toLocalDate().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    LocalDateTime startOfWeek = LocalDateTime.of(startDate, LocalTime.MIN);

    QueryWrapper<Article> articleQw = new QueryWrapper<>();
    articleQw.eq("user_id", userId)
        .ge("create_time", startOfWeek)
        .le("create_time", now)
        .eq("is_deleted", 0)
        .eq("is_draft", 0);
    long articlesWritten = articleMapper.selectCount(articleQw);

    QueryWrapper<UserEvent> eventQw = new QueryWrapper<>();
    eventQw.eq("user_id", userId)
        .eq("event_type", "view")
        .ge("create_time", startOfWeek)
        .le("create_time", now);
    List<UserEvent> views = userEventMapper.selectList(eventQw);

    long totalViewCount = views == null ? 0 : views.size();
    long articlesRead = views == null ? 0
        : views.stream().map(UserEvent::getArticleId).filter(id -> id != null).distinct().count();

    long focusDurationMs = views == null ? 0
        : views.stream().mapToLong(e -> {
          Integer ms = e.getDurationMs();
          return ms == null ? 0 : Math.max(0, ms);
        }).sum();
    long focusDurationMinutes = focusDurationMs / 60000;

    QueryWrapper<Article> myArticlesQw = new QueryWrapper<>();
    myArticlesQw.select("id").eq("user_id", userId).eq("is_deleted", 0);
    List<Article> myArticles = articleMapper.selectList(myArticlesQw);

    long likesReceived = 0;
    if (myArticles != null && !myArticles.isEmpty()) {
      List<Long> myArticleIds = myArticles.stream().map(Article::getId)
          .filter(id -> id != null)
          .collect(Collectors.toList());

      if (!myArticleIds.isEmpty()) {
        QueryWrapper<com.smartlearing.smartlearning.modules.article.entity.ArticleLike> likeQw = new QueryWrapper<>();
        likeQw.in("article_id", myArticleIds)
            .ge("create_time", startOfWeek)
            .le("create_time", now);
        likesReceived = articleLikeMapper.selectCount(likeQw);
      }
    }

    int readScore = (int) Math.min(35, articlesRead * 3);
    int writeScore = (int) Math.min(30, articlesWritten * 10);
    int focusScore = (int) Math.min(25, focusDurationMinutes / 8);
    int likeScore = (int) Math.min(10, likesReceived * 2);
    int absorptionRate = Math.min(100, readScore + writeScore + focusScore + likeScore);

    if (absorptionRate == 0 && totalViewCount > 0) {
      absorptionRate = (int) Math.min(15, totalViewCount);
    }

    Map<String, Object> report = new HashMap<>();
    report.put("articlesWritten", articlesWritten);
    report.put("articlesRead", articlesRead);
    report.put("focusDurationMinutes", focusDurationMinutes);
    report.put("likesReceived", likesReceived);
    report.put("absorptionRate", absorptionRate);
    report.put("periodStart", startDate.toString());
    report.put("periodEnd", now.toLocalDate().toString());

    return report;
  }

  @Override
  public Map<String, Object> getProductivityOverview(String subjectUserId) {
    Long userId;
    try {
      userId = Long.parseLong(subjectUserId);
    } catch (NumberFormatException e) {
      throw new RuntimeException("User not found");
    }

    User me = userMapper.selectById(userId);
    if (me == null) {
      throw new RuntimeException("User not found");
    }

    Map<String, Object> weeklyReport = getWeeklyReport(subjectUserId);
    long articlesWritten = numberValue(weeklyReport.get("articlesWritten"));
    long articlesRead = numberValue(weeklyReport.get("articlesRead"));
    long focusDurationMinutes = numberValue(weeklyReport.get("focusDurationMinutes"));
    long likesReceived = numberValue(weeklyReport.get("likesReceived"));
    long absorptionRate = numberValue(weeklyReport.get("absorptionRate"));

    String suggestedTopic = firstNonBlank(
        me.getOccupation(),
        me.getSchool(),
        me.getCity(),
        me.getProvince(),
        "人工智能"
    );

    List<String> suggestions = buildTopicSuggestions(me, suggestedTopic);

    LinkedHashMap<String, Object> planner = new LinkedHashMap<>();
    planner.put("suggestedTopic", suggestedTopic);
    planner.put("suggestions", suggestions);
    planner.put("summary", buildPlannerSummary(me, articlesRead, articlesWritten, focusDurationMinutes));
    planner.put("quickStats", List.of(
        stat("read", "本周阅读", articlesRead + " 篇", "来自真实阅读记录"),
        stat("write", "本周输出", articlesWritten + " 篇", "来自真实发布内容"),
        stat("focus", "专注时长", focusDurationMinutes + " 分钟", "基于实际停留统计")
    ));

    LinkedHashMap<String, Object> toolkit = new LinkedHashMap<>();
    toolkit.put("tools", List.of(
        tool("study-card", "Review", "学习卡片生成", "把课程、文章或会议纪要压缩成复习友好的结构卡片。", "style",
            "已读 " + articlesRead + " 篇"),
        tool("quiz-builder", "Practice", "一键出题", "根据现有内容自动生成练习题，适合课后训练与团队共学。", "quiz",
            "吸收率 " + absorptionRate + "%"),
        tool("weekly-plan", "Execute", "周计划细化", "把目标拆成每天可执行的动作，让学习安排更可落地。", "calendar_month",
            "专注 " + focusDurationMinutes + " 分钟")
    ));
    toolkit.put("highlights", List.of(
        highlight("最近方向", "当前资料显示你的主要方向偏向「" + suggestedTopic + "」，可直接据此继续拆学习卡片与周计划。"),
        highlight("本周输出", "你本周已完成 " + articlesWritten + " 篇真实内容输出，并获得 " + likesReceived + " 次互动反馈。"),
        highlight("下一步建议", buildNextStepAdvice(articlesRead, articlesWritten, focusDurationMinutes, suggestedTopic))
    ));

    LinkedHashMap<String, Object> defaults = new LinkedHashMap<>();
    defaults.put("studyTitle", suggestedTopic + " 学习笔记");
    defaults.put("quizTitle", suggestedTopic + " 自测题");
    defaults.put("weeklyTitle", suggestedTopic);
    defaults.put("weeklyGoal", buildWeeklyGoal(suggestedTopic, articlesWritten));
    defaults.put("weeklyContext", buildWeeklyContext(articlesRead, articlesWritten, focusDurationMinutes, likesReceived));
    defaults.put("dailyMinutes", resolveDailyMinutes(focusDurationMinutes));
    toolkit.put("defaults", defaults);

    LinkedHashMap<String, Object> overview = new LinkedHashMap<>();
    overview.put("planner", planner);
    overview.put("toolkit", toolkit);
    return overview;
  }

  private Map<String, Object> stat(String key, String label, String value, String hint) {
    LinkedHashMap<String, Object> payload = new LinkedHashMap<>();
    payload.put("key", key);
    payload.put("label", label);
    payload.put("value", value);
    payload.put("hint", hint);
    return payload;
  }

  private Map<String, Object> tool(String id, String tag, String title, String description, String icon, String metric) {
    LinkedHashMap<String, Object> payload = new LinkedHashMap<>();
    payload.put("id", id);
    payload.put("tag", tag);
    payload.put("title", title);
    payload.put("description", description);
    payload.put("icon", icon);
    payload.put("metric", metric);
    return payload;
  }

  private Map<String, Object> highlight(String title, String description) {
    LinkedHashMap<String, Object> payload = new LinkedHashMap<>();
    payload.put("title", title);
    payload.put("description", description);
    return payload;
  }

  private List<String> buildTopicSuggestions(User user, String suggestedTopic) {
    List<String> values = new ArrayList<>();
    addUnique(values, suggestedTopic);
    addUnique(values, user == null ? null : user.getOccupation());
    addUnique(values, user == null ? null : user.getSchool());
    addUnique(values, user == null ? null : user.getCity());
    addUnique(values, user == null ? null : user.getProvince());
    return values.stream().limit(6).collect(Collectors.toList());
  }

  private void addUnique(List<String> values, String raw) {
    if (raw == null) {
      return;
    }
    String normalized = raw.trim();
    if (!normalized.isEmpty() && !values.contains(normalized)) {
      values.add(normalized);
    }
  }

  private String buildPlannerSummary(User user, long articlesRead, long articlesWritten, long focusDurationMinutes) {
    String owner = firstNonBlank(user == null ? null : user.getNickname(), "你");
    return owner + " 这周累计阅读 " + articlesRead + " 篇、输出 " + articlesWritten + " 篇，专注时长约 "
        + focusDurationMinutes + " 分钟，可继续围绕当前方向做阶段化提升。";
  }

  private String buildNextStepAdvice(long articlesRead, long articlesWritten, long focusDurationMinutes, String topic) {
    if (articlesWritten <= 0) {
      return "建议先围绕「" + topic + "」完成一份最小输出，再回到工具箱继续做练习题和周计划。";
    }
    if (focusDurationMinutes < 90) {
      return "你已经开始输出内容，下一步建议把「" + topic + "」拆成 3-5 个短任务，提升连续专注时长。";
    }
    if (articlesRead < 3) {
      return "当前执行节奏不错，建议补充 2-3 篇相关资料阅读，再把重点整理成学习卡片。";
    }
    return "你已经形成较完整的学习闭环，接下来适合把「" + topic + "」继续沉淀成文章或视频脚本。";
  }

  private String buildWeeklyGoal(String topic, long articlesWritten) {
    if (articlesWritten <= 0) {
      return "完成一轮「" + topic + "」核心知识整理，并输出一个最小可展示成果";
    }
    return "围绕「" + topic + "」继续完善本周复盘，并补充一个可发布的进阶版本";
  }

  private String buildWeeklyContext(long articlesRead, long articlesWritten, long focusDurationMinutes, long likesReceived) {
    return "本周已阅读 " + articlesRead + " 篇、输出 " + articlesWritten + " 篇，专注时长约 "
        + focusDurationMinutes + " 分钟，当前互动反馈 " + likesReceived + " 次。请基于这组真实数据安排接下来的执行节奏。";
  }

  private int resolveDailyMinutes(long focusDurationMinutes) {
    if (focusDurationMinutes >= 240) {
      return 120;
    }
    if (focusDurationMinutes >= 120) {
      return 90;
    }
    return 60;
  }

  private long numberValue(Object value) {
    if (value instanceof Number number) {
      return number.longValue();
    }
    if (value == null) {
      return 0L;
    }
    try {
      return Long.parseLong(String.valueOf(value));
    } catch (NumberFormatException ignored) {
      return 0L;
    }
  }

  private String firstNonBlank(String... values) {
    if (values == null) {
      return "";
    }
    for (String value : values) {
      if (value != null && !value.trim().isEmpty()) {
        return value.trim();
      }
    }
    return "";
  }
}
