package com.smartlearing.smartlearning.modules.user.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.smartlearing.smartlearning.modules.article.dao.ArticleShareMapper;
import com.smartlearing.smartlearning.modules.article.entity.Article;
import com.smartlearing.smartlearning.modules.article.entity.ArticleCollect;
import com.smartlearing.smartlearning.modules.article.entity.ArticleLike;
import com.smartlearing.smartlearning.modules.article.entity.ArticleShare;
import com.smartlearing.smartlearning.modules.article.entity.UserEvent;
import com.smartlearing.smartlearning.modules.article.dao.ArticleCollectMapper;
import com.smartlearing.smartlearning.modules.article.dao.ArticleLikeMapper;
import com.smartlearing.smartlearning.modules.article.dao.UserEventMapper;
import com.smartlearing.smartlearning.modules.article.service.ArticleService;
import com.smartlearing.smartlearning.modules.comment.dao.CommentMapper;
import com.smartlearing.smartlearning.modules.comment.entity.Comment;
import com.smartlearing.smartlearning.modules.tag.dao.ArticleTagMapper;
import com.smartlearing.smartlearning.modules.tag.dao.TagMapper;
import com.smartlearing.smartlearning.modules.tag.entity.ArticleTag;
import com.smartlearing.smartlearning.modules.tag.entity.Tag;
import com.smartlearing.smartlearning.modules.user.dao.UserMapper;
import com.smartlearing.smartlearning.modules.user.entity.User;
import com.smartlearing.smartlearning.modules.user.param.UserStatsDto;
import com.smartlearing.smartlearning.modules.user.service.UserExperienceService;
import com.smartlearing.smartlearning.modules.user.service.UserService;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

@Service
public class UserExperienceServiceImpl implements UserExperienceService {

  private static final int AUDIT_STATUS_APPROVED = 0;
  private static final int AUDIT_STATUS_PENDING = 1;
  private static final int AUDIT_STATUS_DRAFT = 2;
  private static final int AUDIT_STATUS_REJECTED = 3;
  private static final int DEFAULT_SPACE_PAGE_SIZE = 6;
  private static final int MAX_SPACE_PAGE_SIZE = 12;
  private static final int DEFAULT_HOME_OVERVIEW_SIZE = 6;
  private static final int DEFAULT_HOME_FEED_SIZE = 10;
  private static final int MAX_HOME_FEED_SIZE = 20;
  private static final int DEFAULT_HOME_CANDIDATE_SIZE = 120;
  private static final int DEFAULT_HOME_FRESH_POOL_SIZE = 24;
  private static final int HOME_FEED_CURSOR_SENTINEL_SIZE = 1;
  private static final int MIN_VALID_DWELL_MS = 8000;
  private static final int MAX_VALID_DWELL_MS = 600000;
  private static final int CAPPED_DWELL_MS = 180000;
  private static final int HOME_PREFERRED_TAG_LIMIT = 8;

  private final ArticleService articleService;
  private final ArticleCollectMapper articleCollectMapper;
  private final ArticleLikeMapper articleLikeMapper;
  private final UserEventMapper userEventMapper;
  private final ArticleShareMapper articleShareMapper;
  private final ArticleTagMapper articleTagMapper;
  private final TagMapper tagMapper;
  private final CommentMapper commentMapper;
  private final UserMapper userMapper;
  private final UserService userService;

  public UserExperienceServiceImpl(ArticleService articleService,
      ArticleCollectMapper articleCollectMapper,
      ArticleLikeMapper articleLikeMapper,
      UserEventMapper userEventMapper,
      ArticleShareMapper articleShareMapper,
      ArticleTagMapper articleTagMapper,
      TagMapper tagMapper,
      CommentMapper commentMapper,
      UserMapper userMapper,
      UserService userService) {
    this.articleService = articleService;
    this.articleCollectMapper = articleCollectMapper;
    this.articleLikeMapper = articleLikeMapper;
    this.userEventMapper = userEventMapper;
    this.articleShareMapper = articleShareMapper;
    this.articleTagMapper = articleTagMapper;
    this.tagMapper = tagMapper;
    this.commentMapper = commentMapper;
    this.userMapper = userMapper;
    this.userService = userService;
  }

  @Override
  public Map<String, Object> buildHomeOverview(Long viewerId) {
    HomeFeedResult feedResult = resolveHomeFeed(viewerId, null, DEFAULT_HOME_OVERVIEW_SIZE);
    List<Map<String, Object>> recommendedContents = feedResult.articles.stream()
        .map(article -> toHomeCard(article, feedResult.commentCountMap))
        .toList();

    Map<String, Object> response = new LinkedHashMap<>();
    response.put("hero", buildHomeHero(feedResult.articles));
    response.put("recommendedContents", recommendedContents);
    response.put("feed", recommendedContents);
    response.put("spotlight", buildHomeSpotlight(recommendedContents));
    response.put("trendingTopics", buildHomeTrendingTopics(recommendedContents));
    return response;
  }

  @Override
  public Map<String, Object> buildHomeFeed(Long viewerId, Long lastId, Integer limit) {
    int pageSize = normalizeHomeFeedSize(limit);
    HomeFeedResult feedResult = resolveHomeFeed(viewerId, lastId, pageSize);
    Map<String, Object> response = new LinkedHashMap<>();
    response.put("list", feedResult.articles);
    response.put("nextLastId", feedResult.nextLastId);
    return response;
  }

  @Override
  public Map<String, Object> buildMySpace(Long userId) {
    User user = resolveUser(userId);
    UserStatsDto stats = userService.getUserStats(userId);
    long articleCount = countOwnerArticles(userId);
    ArticlePageResult collectedPage = resolveCollectedArticlePage(userId, 1, DEFAULT_SPACE_PAGE_SIZE);
    ArticlePageResult likedPage = resolveLikedArticlePage(userId, 1, DEFAULT_SPACE_PAGE_SIZE);
    List<Article> articles = listOwnerArticles(userId, 1, DEFAULT_SPACE_PAGE_SIZE);
    List<Article> collectedArticles = collectedPage.articles;
    List<Article> likedArticles = likedPage.articles;
    Map<Long, Integer> commentCountMap = countCommentTotals(articles);
    Map<Long, Integer> collectedCommentCountMap = countCommentTotals(collectedArticles);
    Map<Long, Integer> likedCommentCountMap = countCommentTotals(likedArticles);

    Map<String, Object> response = new LinkedHashMap<>();
    response.put("profile", buildProfile(user, stats, true));
    response.put("interestTags", buildInterestTags(user, articles));
    response.put("achievements", buildAchievements(stats, true));
    response.put("tabs", List.of(
        Map.of("key", "articles", "label", "发布的文章", "count", articleCount),
        Map.of("key", "collections", "label", "收藏的学习资料", "count", collectedPage.total),
        Map.of("key", "likes", "label", "我的点赞", "count", likedPage.total)
    ));
    response.put("content", Map.of(
        "articles", buildArticleCards(articles, user.getNickname(), commentCountMap, true),
        "collections", buildArticleCards(collectedArticles, user.getNickname(), collectedCommentCountMap, false),
        "likes", buildArticleCards(likedArticles, user.getNickname(), likedCommentCountMap, false)
    ));
    return response;
  }

  @Override
  public Map<String, Object> buildMySpaceContent(Long userId, String tab, Integer page, Integer size) {
    User user = resolveUser(userId);
    String normalizedTab = normalizeMySpaceTab(tab);
    int safePage = normalizePositivePage(page);
    int safeSize = normalizeSpacePageSize(size);
    boolean includeReviewStatus = "articles".equals(normalizedTab);
    List<Article> articles;
    long total;

    if ("collections".equals(normalizedTab)) {
      ArticlePageResult collectedPage = resolveCollectedArticlePage(userId, safePage, safeSize);
      articles = collectedPage.articles;
      total = collectedPage.total;
    } else if ("likes".equals(normalizedTab)) {
      ArticlePageResult likedPage = resolveLikedArticlePage(userId, safePage, safeSize);
      articles = likedPage.articles;
      total = likedPage.total;
    } else {
      articles = listOwnerArticles(userId, safePage, safeSize);
      total = countOwnerArticles(userId);
    }

    Map<Long, Integer> commentCountMap = countCommentTotals(articles);
    Map<String, Object> response = new LinkedHashMap<>();
    response.put("tab", normalizedTab);
    response.put("page", safePage);
    response.put("size", safeSize);
    response.put("total", total);
    response.put("hasMore", (long) safePage * safeSize < total);
    response.put("records", buildArticleCards(articles, user.getNickname(), commentCountMap, includeReviewStatus));
    return response;
  }

  @Override
  public Map<String, Object> buildUserShowcase(Long userId, Long viewerId) {
    User user = resolveUser(userId);
    UserStatsDto stats = userService.getUserStats(userId);
    List<Article> articles = listPublicUserArticles(userId, 6);
    List<Article> collectedArticles = listCollectedArticles(userId, 6);
    Map<Long, Integer> commentCountMap = countCommentTotals(articles);
    Map<Long, Integer> collectedCommentCountMap = countCommentTotals(collectedArticles);

    Map<String, Object> response = new LinkedHashMap<>();
    response.put("viewerId", viewerId == null ? 0L : viewerId);
    response.put("profile", buildProfile(user, stats, false));
    response.put("interestTags", buildInterestTags(user, articles));
    response.put("achievements", buildAchievements(stats, false));
    response.put("tabs", List.of(
        Map.of("key", "works", "label", "代表作品", "count", stats.getArticleCount()),
        Map.of("key", "collections", "label", "公开收藏", "count", collectedArticles.size())
    ));
    response.put("content", Map.of(
        "works", buildArticleCards(articles, user.getNickname(), commentCountMap, false),
        "collections", buildArticleCards(collectedArticles, user.getNickname(), collectedCommentCountMap, false)
    ));
    return response;
  }

  @Override
  public Map<String, Object> buildProfileSettingsOverview(Long userId) {
    User user = resolveUser(userId);
    UserStatsDto stats = userService.getUserStats(userId);
    List<Article> articles = listOwnerArticles(userId, 6);

    Map<String, Object> response = new LinkedHashMap<>();
    response.put("profile", buildProfileSettingsProfile(user, stats));
    response.put("interestTags", buildInterestTags(user, articles));
    response.put("securityCards", buildSecurityCards(user));
    response.put("securityPanels", buildSecurityPanels(user));
    return response;
  }

  private int normalizeHomeFeedSize(Integer limit) {
    if (limit == null || limit <= 0) {
      return DEFAULT_HOME_FEED_SIZE;
    }
    return Math.min(Math.max(1, limit), MAX_HOME_FEED_SIZE);
  }

  private int normalizeHomeFeedCursor(Long lastId) {
    if (lastId == null || lastId <= 0) {
      return 0;
    }
    if (lastId >= Integer.MAX_VALUE) {
      return Integer.MAX_VALUE;
    }
    return lastId.intValue();
  }

  private HomeFeedResult resolveHomeFeed(Long viewerId, Long lastId, int limit) {
    int cursorOffset = normalizeHomeFeedCursor(lastId);
    List<Article> candidates = listHomeCandidateArticles(
        null,
        Math.max(DEFAULT_HOME_CANDIDATE_SIZE, (cursorOffset + limit + HOME_FEED_CURSOR_SENTINEL_SIZE) * 12)
    );
    if (candidates.isEmpty()) {
      return new HomeFeedResult(List.of(), Map.of(), null);
    }

    Map<Long, Integer> commentCountMap = countCommentTotals(candidates);
    Map<Long, List<String>> articleTagMap = buildArticleTagNameMap(candidates);
    HomePreferenceProfile profile = buildHomePreferenceProfile(viewerId);

    List<ArticleScore> scoredArticles = new ArrayList<>();
    for (Article article : candidates) {
      int commentCount = resolveCommentCount(article, commentCountMap);
      double interestMatchScore = viewerId != null && viewerId > 0
          ? calculateInterestMatchScore(article, profile, articleTagMap)
          : 0D;
      double heatScore = calculateHeatScore(article, commentCount);
      double freshnessScore = calculateFreshnessScore(article);
      double behaviorBoost = viewerId != null && viewerId > 0
          ? calculateBehaviorBoost(article, profile, articleTagMap)
          : 0D;
      double dwellScore = viewerId != null && viewerId > 0
          ? calculateDwellScore(article, profile, articleTagMap)
          : 0D;
      double totalScore = interestMatchScore + heatScore + freshnessScore + behaviorBoost + dwellScore;
      scoredArticles.add(new ArticleScore(article, totalScore));
    }

    scoredArticles.sort((left, right) -> {
      int scoreCompare = Double.compare(right.totalScore, left.totalScore);
      if (scoreCompare != 0) {
        return scoreCompare;
      }
      return Long.compare(
          right.article.getId() == null ? 0L : right.article.getId(),
          left.article.getId() == null ? 0L : left.article.getId()
      );
    });

    List<Article> rankedArticles = scoredArticles.stream()
        .map(articleScore -> articleScore.article)
        .toList();
    List<Article> latestPool = candidates.subList(0, Math.min(DEFAULT_HOME_FRESH_POOL_SIZE, candidates.size()));
    List<Article> mergedWindow = injectFreshArticles(
        rankedArticles,
        latestPool,
        Math.min(rankedArticles.size(), Math.max(DEFAULT_HOME_CANDIDATE_SIZE, rankedArticles.size()))
    );
    int fromIndex = Math.min(cursorOffset, mergedWindow.size());
    int toIndex = Math.min(cursorOffset + limit, mergedWindow.size());
    List<Article> result = new ArrayList<>(mergedWindow.subList(fromIndex, toIndex));
    enrichHomeFeedArticles(result, articleTagMap, commentCountMap);

    Map<Long, Integer> resultCommentCountMap = new HashMap<>();
    for (Article article : result) {
      if (article != null && article.getId() != null) {
        resultCommentCountMap.put(article.getId(), commentCountMap.getOrDefault(article.getId(), 0));
      }
    }

    Long nextLastId = mergedWindow.size() > toIndex ? (long) toIndex : null;
    return new HomeFeedResult(result, resultCommentCountMap, nextLastId);
  }

  private List<Article> listHomeCandidateArticles(Long lastId, int limit) {
    QueryWrapper<Article> queryWrapper = new QueryWrapper<>();
    queryWrapper.eq("is_deleted", 0)
        .eq("is_draft", 0);
    if (lastId != null && lastId > 0) {
      queryWrapper.lt("id", lastId);
    }
    queryWrapper.orderByDesc("id")
        .last("LIMIT " + Math.max(1, limit));
    return articleService.list(queryWrapper);
  }

  private Map<Long, List<String>> buildArticleTagNameMap(List<Article> articles) {
    if (articles == null || articles.isEmpty()) {
      return Collections.emptyMap();
    }

    LinkedHashSet<Long> articleIds = new LinkedHashSet<>();
    Map<Long, Article> articleMap = new LinkedHashMap<>();
    for (Article article : articles) {
      if (article == null || article.getId() == null) {
        continue;
      }
      articleIds.add(article.getId());
      articleMap.put(article.getId(), article);
    }
    if (articleIds.isEmpty()) {
      return Collections.emptyMap();
    }

    QueryWrapper<ArticleTag> articleTagQuery = new QueryWrapper<>();
    articleTagQuery.in("article_id", articleIds);
    List<ArticleTag> links = articleTagMapper.selectList(articleTagQuery);

    LinkedHashSet<Long> tagIds = new LinkedHashSet<>();
    if (links != null) {
      for (ArticleTag link : links) {
        if (link != null && link.getTagId() != null) {
          tagIds.add(link.getTagId());
        }
      }
    }

    Map<Long, String> tagNameMap = new HashMap<>();
    if (!tagIds.isEmpty()) {
      List<Tag> tags = tagMapper.selectBatchIds(tagIds);
      if (tags != null) {
        for (Tag tag : tags) {
          if (tag != null && tag.getId() != null && StringUtils.hasText(tag.getName())) {
            tagNameMap.put(tag.getId(), tag.getName().trim());
          }
        }
      }
    }

    Map<Long, List<String>> articleTagMap = new LinkedHashMap<>();
    for (Long articleId : articleIds) {
      articleTagMap.put(articleId, new ArrayList<>());
    }

    if (links != null) {
      for (ArticleTag link : links) {
        if (link == null || link.getArticleId() == null || link.getTagId() == null) {
          continue;
        }
        String tagName = tagNameMap.get(link.getTagId());
        if (!StringUtils.hasText(tagName)) {
          continue;
        }
        articleTagMap.computeIfAbsent(link.getArticleId(), key -> new ArrayList<>()).add(tagName);
      }
    }

    for (Map.Entry<Long, Article> entry : articleMap.entrySet()) {
      List<String> tags = articleTagMap.computeIfAbsent(entry.getKey(), key -> new ArrayList<>());
      String category = resolveCategory(entry.getValue());
      if (StringUtils.hasText(category) && !tags.contains(category)) {
        tags.add(category);
      }
      if ("primary".equals(resolveTone(entry.getValue())) && !tags.contains("知识分享")) {
        tags.add("知识分享");
      }
    }
    return articleTagMap;
  }

  private HomePreferenceProfile buildHomePreferenceProfile(Long viewerId) {
    HomePreferenceProfile profile = new HomePreferenceProfile();
    if (viewerId == null || viewerId <= 0) {
      return profile;
    }

    User user = userMapper.selectById(viewerId);
    applyStaticInterestTags(profile, user);

    LinkedHashMap<Long, Double> interactionArticleWeightMap = new LinkedHashMap<>();
    LinkedHashMap<Long, Double> dwellArticleWeightMap = new LinkedHashMap<>();

    QueryWrapper<ArticleCollect> collectQuery = new QueryWrapper<>();
    collectQuery.eq("user_id", viewerId).orderByDesc("id").last("limit 160");
    List<ArticleCollect> collects = articleCollectMapper.selectList(collectQuery);
    if (collects != null) {
      for (int index = 0; index < collects.size(); index++) {
        ArticleCollect collect = collects.get(index);
        if (collect == null || collect.getArticleId() == null) {
          continue;
        }
        double recencyFactor = Math.max(0.45D, 1D - (index / 220D));
        interactionArticleWeightMap.merge(collect.getArticleId(), 4.2D * recencyFactor, Double::sum);
        profile.collectedArticleIds.add(collect.getArticleId());
      }
    }

    QueryWrapper<ArticleLike> likeQuery = new QueryWrapper<>();
    likeQuery.eq("user_id", viewerId).orderByDesc("id").last("limit 160");
    List<ArticleLike> likes = articleLikeMapper.selectList(likeQuery);
    if (likes != null) {
      for (int index = 0; index < likes.size(); index++) {
        ArticleLike like = likes.get(index);
        if (like == null || like.getArticleId() == null) {
          continue;
        }
        double recencyFactor = Math.max(0.40D, 1D - (index / 240D));
        interactionArticleWeightMap.merge(like.getArticleId(), 2.8D * recencyFactor, Double::sum);
        profile.likedArticleIds.add(like.getArticleId());
      }
    }

    QueryWrapper<Article> publishQuery = new QueryWrapper<>();
    publishQuery.eq("user_id", viewerId)
        .eq("is_deleted", 0)
        .eq("is_draft", 0)
        .orderByDesc("id")
        .last("limit 80");
    List<Article> publishedArticles = articleService.list(publishQuery);
    if (publishedArticles != null) {
      for (int index = 0; index < publishedArticles.size(); index++) {
        Article article = publishedArticles.get(index);
        if (article == null || article.getId() == null) {
          continue;
        }
        double recencyFactor = Math.max(0.50D, 1D - (index / 160D));
        interactionArticleWeightMap.merge(article.getId(), 1.8D * recencyFactor, Double::sum);
      }
    }

    QueryWrapper<UserEvent> viewQuery = new QueryWrapper<>();
    viewQuery.eq("user_id", viewerId)
        .eq("event_type", "view")
        .orderByDesc("id")
        .last("limit 260");
    List<UserEvent> views = userEventMapper.selectList(viewQuery);
    if (views != null) {
      for (int index = 0; index < views.size(); index++) {
        UserEvent view = views.get(index);
        if (view == null || view.getArticleId() == null) {
          continue;
        }
        int durationMs = view.getDurationMs() == null ? 0 : Math.max(0, view.getDurationMs());
        if (durationMs < MIN_VALID_DWELL_MS || durationMs > MAX_VALID_DWELL_MS) {
          continue;
        }
        int cappedDuration = Math.min(durationMs, CAPPED_DWELL_MS);
        double recencyFactor = Math.max(0.35D, 1D - (index / 320D));
        double dwellWeight = (0.6D + ((double) cappedDuration / CAPPED_DWELL_MS) * 0.6D) * recencyFactor;
        dwellArticleWeightMap.merge(view.getArticleId(), dwellWeight, Double::sum);
      }
    }

    LinkedHashSet<Long> articleIds = new LinkedHashSet<>();
    articleIds.addAll(interactionArticleWeightMap.keySet());
    articleIds.addAll(dwellArticleWeightMap.keySet());
    if (articleIds.isEmpty()) {
      return profile;
    }

    Map<Long, Article> articleMap = loadArticleMap(articleIds);
    Map<Long, List<String>> articleTagMap = buildArticleTagNameMap(new ArrayList<>(articleMap.values()));

    for (Map.Entry<Long, Double> entry : interactionArticleWeightMap.entrySet()) {
      Article article = articleMap.get(entry.getKey());
      if (article == null) {
        continue;
      }
      List<String> tags = articleTagMap.getOrDefault(entry.getKey(), List.of());
      applyInterestSignal(profile, article, tags, entry.getValue());
    }

    for (Long articleId : profile.collectedArticleIds) {
      Article article = articleMap.get(articleId);
      if (article == null) {
        continue;
      }
      List<String> tags = articleTagMap.getOrDefault(articleId, List.of());
      applyBehaviorTagSet(profile.collectTagSignals, tags);
    }

    for (Long articleId : profile.likedArticleIds) {
      Article article = articleMap.get(articleId);
      if (article == null) {
        continue;
      }
      List<String> tags = articleTagMap.getOrDefault(articleId, List.of());
      applyBehaviorTagSet(profile.likeTagSignals, tags);
    }

    for (Map.Entry<Long, Double> entry : dwellArticleWeightMap.entrySet()) {
      Article article = articleMap.get(entry.getKey());
      if (article == null) {
        continue;
      }
      List<String> tags = articleTagMap.getOrDefault(entry.getKey(), List.of());
      applyDwellSignal(profile, article, tags, entry.getValue());
    }

    return profile;
  }

  private void applyStaticInterestTags(HomePreferenceProfile profile, User user) {
    if (profile == null || user == null || !StringUtils.hasText(user.getOccupation())) {
      return;
    }

    String occupation = user.getOccupation().trim().toLowerCase();
    if (occupation.contains("ai") || occupation.contains("模型")) {
      profile.interestTagWeights.merge("AI 写作", 2.2D, Double::sum);
      profile.typeWeights.merge("ai_article", 1.6D, Double::sum);
    }
    if (occupation.contains("视频") || occupation.contains("导演")) {
      profile.interestTagWeights.merge("视频创作", 2.2D, Double::sum);
      profile.typeWeights.merge("video", 1.6D, Double::sum);
    }
    if (occupation.contains("老师") || occupation.contains("教育")) {
      profile.interestTagWeights.merge("学习设计", 2.0D, Double::sum);
      profile.interestTagWeights.merge("知识分享", 1.4D, Double::sum);
      profile.typeWeights.merge("article", 1.0D, Double::sum);
    }
  }

  private void applyInterestSignal(HomePreferenceProfile profile, Article article, List<String> tags, double weight) {
    if (profile == null || article == null || weight <= 0D) {
      return;
    }

    for (String tag : tags) {
      if (StringUtils.hasText(tag)) {
        profile.interestTagWeights.merge(tag, weight, Double::sum);
      }
    }

    String articleType = normalizeArticleType(article);
    if (StringUtils.hasText(articleType)) {
      profile.typeWeights.merge(articleType, weight * 0.65D, Double::sum);
    }
  }

  private void applyBehaviorTagSet(Set<String> signalSet, List<String> tags) {
    if (signalSet == null || tags == null || tags.isEmpty()) {
      return;
    }
    for (String tag : tags) {
      if (StringUtils.hasText(tag)) {
        signalSet.add(tag);
      }
    }
  }

  private void applyDwellSignal(HomePreferenceProfile profile, Article article, List<String> tags, double weight) {
    if (profile == null || article == null || weight <= 0D) {
      return;
    }

    for (String tag : tags) {
      if (StringUtils.hasText(tag)) {
        profile.dwellTagWeights.merge(tag, weight, Double::sum);
      }
    }

    String articleType = normalizeArticleType(article);
    if (StringUtils.hasText(articleType)) {
      profile.dwellTypeWeights.merge(articleType, weight * 0.6D, Double::sum);
    }
  }

  private Map<Long, Article> loadArticleMap(Set<Long> articleIds) {
    if (articleIds == null || articleIds.isEmpty()) {
      return Collections.emptyMap();
    }

    List<Article> articles = articleService.listByIds(articleIds);
    Map<Long, Article> articleMap = new LinkedHashMap<>();
    if (articles != null) {
      for (Article article : articles) {
        if (article != null && article.getId() != null) {
          articleMap.put(article.getId(), article);
        }
      }
    }
    return articleMap;
  }

  private double calculateInterestMatchScore(Article article, HomePreferenceProfile profile,
      Map<Long, List<String>> articleTagMap) {
    if (article == null || profile == null) {
      return 0D;
    }

    double score = 0D;
    List<String> tags = articleTagMap.getOrDefault(article.getId(), List.of());
    for (String tag : tags) {
      score += profile.interestTagWeights.getOrDefault(tag, 0D);
    }
    score = Math.min(score, 8.0D);

    String articleType = normalizeArticleType(article);
    if (StringUtils.hasText(articleType)) {
      score += Math.min(2.2D, profile.typeWeights.getOrDefault(articleType, 0D));
    }
    return score;
  }

  private double calculateHeatScore(Article article, int commentCount) {
    if (article == null) {
      return 0D;
    }
    double rawHeat = safeInt(article.getLikeCount()) * 1.0D
        + commentCount * 3.0D
        + safeInt(article.getCollectCount()) * 2.0D
        + safeInt(article.getShareCount()) * 4.0D;
    return Math.log1p(Math.max(0D, rawHeat));
  }

  private double calculateFreshnessScore(Article article) {
    if (article == null || article.getCreateTime() == null) {
      return 0D;
    }
    double hoursSincePublish = Math.max(0D,
        Duration.between(article.getCreateTime(), LocalDateTime.now()).toMinutes() / 60D);
    return Math.max(0D, 6D - (hoursSincePublish / 24D));
  }

  private double calculateBehaviorBoost(Article article, HomePreferenceProfile profile,
      Map<Long, List<String>> articleTagMap) {
    if (article == null || profile == null) {
      return 0D;
    }

    double boost = 0D;
    List<String> tags = articleTagMap.getOrDefault(article.getId(), List.of());
    if (tags.stream().anyMatch(profile.collectTagSignals::contains)) {
      boost += 1.5D;
    }
    if (tags.stream().anyMatch(profile.likeTagSignals::contains)) {
      boost += 0.8D;
    }
    return boost;
  }

  private double calculateDwellScore(Article article, HomePreferenceProfile profile,
      Map<Long, List<String>> articleTagMap) {
    if (article == null || profile == null) {
      return 0D;
    }

    double tagScore = 0D;
    for (String tag : articleTagMap.getOrDefault(article.getId(), List.of())) {
      tagScore = Math.max(tagScore, profile.dwellTagWeights.getOrDefault(tag, 0D));
    }

    String articleType = normalizeArticleType(article);
    double typeScore = StringUtils.hasText(articleType)
        ? profile.dwellTypeWeights.getOrDefault(articleType, 0D)
        : 0D;

    double normalizedTagScore = Math.min(1.2D, tagScore * 0.5D);
    double normalizedTypeScore = Math.min(0.8D, typeScore * 0.3D);
    return normalizedTagScore + normalizedTypeScore;
  }

  private List<Article> injectFreshArticles(List<Article> rankedArticles, List<Article> latestPool, int limit) {
    if (rankedArticles == null || rankedArticles.isEmpty() || limit <= 0) {
      return List.of();
    }

    List<Article> result = new ArrayList<>(rankedArticles.subList(0, Math.min(limit, rankedArticles.size())));
    Set<Long> selectedIds = new LinkedHashSet<>();
    for (Article article : result) {
      if (article != null && article.getId() != null) {
        selectedIds.add(article.getId());
      }
    }

    int[] insertPositions = {1, 4, 7};
    int latestIndex = 0;
    for (int insertPosition : insertPositions) {
      if (insertPosition >= limit || latestPool == null || latestPool.isEmpty()) {
        break;
      }
      Article freshArticle = null;
      while (latestIndex < latestPool.size()) {
        Article candidate = latestPool.get(latestIndex++);
        if (candidate != null && candidate.getId() != null && !selectedIds.contains(candidate.getId())) {
          freshArticle = candidate;
          break;
        }
      }
      if (freshArticle == null) {
        break;
      }

      int targetIndex = Math.min(insertPosition, result.size());
      result.add(targetIndex, freshArticle);
      selectedIds.add(freshArticle.getId());
      if (result.size() > limit) {
        Article removed = result.remove(result.size() - 1);
        if (removed != null && removed.getId() != null && result.stream().noneMatch(
            article -> article != null && Objects.equals(article.getId(), removed.getId()))) {
          selectedIds.remove(removed.getId());
        }
      }
    }

    if (result.size() < limit) {
      for (Article article : rankedArticles) {
        if (article == null || article.getId() == null || selectedIds.contains(article.getId())) {
          continue;
        }
        result.add(article);
        selectedIds.add(article.getId());
        if (result.size() >= limit) {
          break;
        }
      }
    }
    return result;
  }

  private void enrichHomeFeedArticles(List<Article> articles, Map<Long, List<String>> articleTagMap,
      Map<Long, Integer> commentCountMap) {
    if (articles == null || articles.isEmpty()) {
      return;
    }

    LinkedHashSet<Long> authorIds = new LinkedHashSet<>();
    for (Article article : articles) {
      if (article != null && article.getUserId() != null) {
        authorIds.add(article.getUserId());
      }
    }

    Map<Long, User> authorMap = new HashMap<>();
    if (!authorIds.isEmpty()) {
      List<User> authors = userMapper.selectBatchIds(authorIds);
      if (authors != null) {
        for (User author : authors) {
          if (author != null && author.getId() != null) {
            authorMap.put(author.getId(), author);
          }
        }
      }
    }

    for (Article article : articles) {
      if (article == null) {
        continue;
      }
      normalizeHomeFeedArticleShape(article);
      User author = article.getUserId() == null ? null : authorMap.get(article.getUserId());
      article.setAuthorName(displayName(author));
      article.setAuthorAvatar(author == null ? "" : stringValue(author.getAvatar()));
      article.setCommentCount(commentCountMap.getOrDefault(article.getId(), 0));
      article.setTags(articleTagMap.getOrDefault(article.getId(), List.of()));
    }
  }

  private void normalizeHomeFeedArticleShape(Article article) {
    if (article == null) {
      return;
    }
    if (!StringUtils.hasText(article.getContentType())) {
      article.setContentType(StringUtils.hasText(article.getMediaType()) ? article.getMediaType() : "article");
    }
    if (!StringUtils.hasText(article.getMediaType())) {
      article.setMediaType(StringUtils.hasText(article.getContentType()) ? article.getContentType() : "article");
    }
    if (!StringUtils.hasText(article.getMediaUrl()) && StringUtils.hasText(article.getVideoUrl())) {
      article.setMediaUrl(article.getVideoUrl());
    }
    if (!StringUtils.hasText(article.getCoverUrl()) && StringUtils.hasText(article.getCover())) {
      article.setCoverUrl(article.getCover());
    }
    if (!StringUtils.hasText(article.getExcerpt())) {
      article.setExcerpt(resolveExcerpt(article));
    }
  }

  private String normalizeArticleType(Article article) {
    if (article == null) {
      return "";
    }
    String rawType = StringUtils.hasText(article.getContentType())
        ? article.getContentType().trim().toLowerCase()
        : (StringUtils.hasText(article.getMediaType()) ? article.getMediaType().trim().toLowerCase() : "");
    if ("video".equals(rawType)) {
      return "video";
    }
    if ("ai_article".equals(rawType) || "tool".equals(rawType)) {
      return "ai_article";
    }
    return "article";
  }

  private List<Article> listPublishedArticles(int limit) {
    QueryWrapper<Article> queryWrapper = new QueryWrapper<>();
    queryWrapper.eq("is_deleted", 0)
        .eq("is_draft", 0)
        .orderByDesc("id")
        .last("LIMIT " + Math.max(1, limit));
    return articleService.list(queryWrapper);
  }

  private List<Article> listOwnerArticles(Long userId, int limit) {
    return listOwnerArticles(userId, 1, limit);
  }

  private List<Article> listOwnerArticles(Long userId, int page, int size) {
    if (userId == null || userId <= 0) {
      return List.of();
    }

    QueryWrapper<Article> queryWrapper = new QueryWrapper<>();
    queryWrapper.eq("user_id", userId)
        .eq("is_deleted", 0)
        .orderByDesc("id")
        .last("LIMIT " + resolveOffset(page, size) + "," + Math.max(1, size));
    return articleService.list(queryWrapper);
  }

  private List<Article> listPublicUserArticles(Long userId, int limit) {
    QueryWrapper<Article> queryWrapper = new QueryWrapper<>();
    queryWrapper.eq("user_id", userId)
        .eq("is_deleted", 0)
        .eq("is_draft", AUDIT_STATUS_APPROVED)
        .orderByDesc("id")
        .last("LIMIT " + Math.max(1, limit));
    return articleService.list(queryWrapper);
  }

  private List<Article> listCollectedArticles(Long userId, int limit) {
    return resolveCollectedArticlePage(userId, 1, limit).articles;
  }

  private List<Article> listLikedArticles(Long userId, int limit) {
    return resolveLikedArticlePage(userId, 1, limit).articles;
  }

  private long countOwnerArticles(Long userId) {
    if (userId == null || userId <= 0) {
      return 0L;
    }

    QueryWrapper<Article> queryWrapper = new QueryWrapper<>();
    queryWrapper.eq("user_id", userId).eq("is_deleted", 0);
    return articleService.count(queryWrapper);
  }

  private ArticlePageResult resolveCollectedArticlePage(Long userId, int page, int size) {
    return resolveInteractionArticlePage(collectInteractionArticleIds(userId, true), page, size);
  }

  private ArticlePageResult resolveLikedArticlePage(Long userId, int page, int size) {
    return resolveInteractionArticlePage(collectInteractionArticleIds(userId, false), page, size);
  }

  private ArticlePageResult resolveInteractionArticlePage(List<Long> orderedArticleIds, int page, int size) {
    if (orderedArticleIds == null || orderedArticleIds.isEmpty()) {
      return new ArticlePageResult(List.of(), 0L);
    }

    List<Long> visibleArticleIds = filterVisibleArticleIds(orderedArticleIds);
    if (visibleArticleIds.isEmpty()) {
      return new ArticlePageResult(List.of(), 0L);
    }

    List<Long> pageArticleIds = sliceArticleIds(visibleArticleIds, page, size);
    return new ArticlePageResult(fetchVisibleArticles(pageArticleIds), visibleArticleIds.size());
  }

  private List<Long> collectInteractionArticleIds(Long userId, boolean collectTab) {
    if (userId == null || userId <= 0) {
      return List.of();
    }

    List<Long> articleIds = new ArrayList<>();
    Set<Long> seenArticleIds = new LinkedHashSet<>();

    if (collectTab) {
      QueryWrapper<ArticleCollect> collectQueryWrapper = new QueryWrapper<>();
      collectQueryWrapper.eq("user_id", userId).orderByDesc("id");
      List<ArticleCollect> collectedRecords = articleCollectMapper.selectList(collectQueryWrapper);
      if (collectedRecords == null || collectedRecords.isEmpty()) {
        return List.of();
      }

      for (ArticleCollect collect : collectedRecords) {
        Long articleId = collect == null ? null : collect.getArticleId();
        if (articleId == null || articleId <= 0 || !seenArticleIds.add(articleId)) {
          continue;
        }
        articleIds.add(articleId);
      }
      return articleIds;
    }

    QueryWrapper<ArticleLike> likeQueryWrapper = new QueryWrapper<>();
    likeQueryWrapper.eq("user_id", userId).orderByDesc("id");
    List<ArticleLike> likedRecords = articleLikeMapper.selectList(likeQueryWrapper);
    if (likedRecords == null || likedRecords.isEmpty()) {
      return List.of();
    }

    for (ArticleLike like : likedRecords) {
      Long articleId = like == null ? null : like.getArticleId();
      if (articleId == null || articleId <= 0 || !seenArticleIds.add(articleId)) {
        continue;
      }
      articleIds.add(articleId);
    }
    return articleIds;
  }

  private List<Long> filterVisibleArticleIds(List<Long> articleIds) {
    if (articleIds == null || articleIds.isEmpty()) {
      return List.of();
    }

    QueryWrapper<Article> articleQueryWrapper = new QueryWrapper<>();
    articleQueryWrapper.in("id", articleIds)
        .eq("is_deleted", 0)
        .eq("is_draft", 0);

    List<Article> visibleArticles = articleService.list(articleQueryWrapper);
    if (visibleArticles == null || visibleArticles.isEmpty()) {
      return List.of();
    }

    Map<Long, Article> articleMap = new LinkedHashMap<>();
    for (Article article : visibleArticles) {
      if (article != null && article.getId() != null) {
        articleMap.put(article.getId(), article);
      }
    }

    List<Long> visibleArticleIds = new ArrayList<>();
    for (Long articleId : articleIds) {
      if (articleMap.containsKey(articleId)) {
        visibleArticleIds.add(articleId);
      }
    }
    return visibleArticleIds;
  }

  private List<Long> sliceArticleIds(List<Long> articleIds, int page, int size) {
    if (articleIds == null || articleIds.isEmpty()) {
      return List.of();
    }

    int safePage = normalizePositivePage(page);
    int safeSize = normalizeSpacePageSize(size);
    int offset = resolveOffset(safePage, safeSize);
    if (offset >= articleIds.size()) {
      return List.of();
    }

    int endIndex = Math.min(articleIds.size(), offset + safeSize);
    return new ArrayList<>(articleIds.subList(offset, endIndex));
  }

  private List<Article> fetchVisibleArticles(List<Long> orderedArticleIds) {
    if (orderedArticleIds == null || orderedArticleIds.isEmpty()) {
      return List.of();
    }

    QueryWrapper<Article> articleQueryWrapper = new QueryWrapper<>();
    articleQueryWrapper.in("id", orderedArticleIds)
        .eq("is_deleted", 0)
        .eq("is_draft", 0);

    List<Article> articles = articleService.list(articleQueryWrapper);
    if (articles == null || articles.isEmpty()) {
      return List.of();
    }

    Map<Long, Article> articleMap = new LinkedHashMap<>();
    for (Article article : articles) {
      if (article != null && article.getId() != null) {
        articleMap.put(article.getId(), article);
      }
    }

    List<Article> orderedArticles = new ArrayList<>();
    for (Long articleId : orderedArticleIds) {
      Article article = articleMap.get(articleId);
      if (article != null) {
        orderedArticles.add(article);
      }
    }
    return orderedArticles;
  }

  private int normalizePositivePage(Integer page) {
    return page == null || page < 1 ? 1 : page;
  }

  private int normalizeSpacePageSize(Integer size) {
    if (size == null || size < 1) {
      return DEFAULT_SPACE_PAGE_SIZE;
    }
    return Math.min(MAX_SPACE_PAGE_SIZE, size);
  }

  private int resolveOffset(int page, int size) {
    int safePage = Math.max(1, page);
    int safeSize = Math.max(1, size);
    return (safePage - 1) * safeSize;
  }

  private String normalizeMySpaceTab(String tab) {
    String normalized = tab == null ? "" : tab.trim().toLowerCase();
    if ("collections".equals(normalized) || "likes".equals(normalized)) {
      return normalized;
    }
    return "articles";
  }

  private Map<String, Object> buildHomeHero(List<Article> articles) {
    long publishedArticleCount = countPublishedArticles();
    long creatorCount = countPublishedCreators();
    long commentCount = countTotalComments();

    Article latestArticle = articles.isEmpty() ? null : articles.get(0);
    String latestTitle = latestArticle == null
        ? "第一批真实社区内容"
        : (StringUtils.hasText(latestArticle.getTitle()) ? latestArticle.getTitle() : "最新社区内容");
    String latestAuthor = latestArticle == null
        ? "创作者"
        : displayName(latestArticle.getUserId() == null ? null : userMapper.selectById(latestArticle.getUserId()));

    Map<String, Object> hero = new LinkedHashMap<>();
    hero.put("eyebrow", publishedArticleCount > 0 ? "社区实时概览" : "社区内容准备中");
    hero.put("title", publishedArticleCount > 0
        ? "社区已汇聚 " + compactNumber(publishedArticleCount) + " 篇真实内容"
        : "社区正在等待第一批真实内容");
    hero.put("description", publishedArticleCount > 0
        ? "最近更新来自 " + latestAuthor + " 的《" + latestTitle + "》，首页卡片与指标都已切换为真实聚合数据。"
        : "首页已经切换到真实后端聚合，待内容发布后这里会自动展示最新社区动态。");
    hero.put("primaryAction", Map.of("label", "立即发布视频", "to", "/creator/video"));
    hero.put("secondaryAction", Map.of("label", "查看学习小组", "to", "/groups"));
    hero.put("metrics", List.of(
        Map.of("label", "社区用户", "value", compactNumber(countActiveUsers())),
        Map.of("label", "内容作者", "value", compactNumber(creatorCount)),
        Map.of("label", "累计评论", "value", compactNumber(commentCount))
    ));
    return hero;
  }

  private Map<String, Object> buildHomeSpotlight(List<Map<String, Object>> recommendedContents) {
    if (recommendedContents == null || recommendedContents.isEmpty()) {
      return Map.of();
    }

    Map<String, Object> primaryCard = recommendedContents.get(0);
    String title = objectString(primaryCard.get("title"));
    String author = objectString(primaryCard.get("author"));
    String time = objectString(primaryCard.get("time"));
    String summary = objectString(primaryCard.get("summary"));
    String targetTo = resolveContentLink(primaryCard);
    String authorId = objectString(primaryCard.get("authorId"));

    Map<String, Object> spotlight = new LinkedHashMap<>();
    spotlight.put("title", StringUtils.hasText(title) ? title : "最新社区内容");
    spotlight.put("description", StringUtils.hasText(summary)
        ? author + " · " + time + " · " + summary
        : author + " · " + time + " 发布了最新社区内容。");
    spotlight.put("primaryAction", Map.of("label", "阅读这篇内容", "to", targetTo));
    spotlight.put("secondaryAction", Map.of(
        "label", StringUtils.hasText(authorId) ? "查看作者主页" : "浏览社区动态",
        "to", StringUtils.hasText(authorId) ? "/users/" + authorId : "/"
    ));
    spotlight.put("items", buildHomeSpotlightItems(recommendedContents));
    return spotlight;
  }

  private List<Map<String, Object>> buildHomeSpotlightItems(List<Map<String, Object>> recommendedContents) {
    List<Map<String, Object>> items = new ArrayList<>();
    if (recommendedContents == null || recommendedContents.isEmpty()) {
      return items;
    }

    for (int index = 0; index < Math.min(3, recommendedContents.size()); index++) {
      Map<String, Object> card = recommendedContents.get(index);
      items.add(Map.of(
          "key", "spotlight-item-" + index,
          "title", objectString(card.get("title")),
          "description", objectString(card.get("badge")) + " · "
              + objectString(card.get("likes")) + " 点赞 · "
              + objectString(card.get("comments")) + " 评论",
          "accent", objectString(card.get("accent")),
          "to", resolveContentLink(card)
      ));
    }

    return items;
  }

  private List<Map<String, Object>> buildHomeTrendingTopics(List<Map<String, Object>> recommendedContents) {
    List<Map<String, Object>> topics = new ArrayList<>();
    if (recommendedContents == null || recommendedContents.isEmpty()) {
      return topics;
    }

    for (int index = 0; index < Math.min(4, recommendedContents.size()); index++) {
      Map<String, Object> card = recommendedContents.get(index);
      String badge = objectString(card.get("badge"));
      String title = objectString(card.get("title"));
      String comments = objectString(card.get("comments"));
      topics.add(Map.of(
          "rank", String.format("%02d", index + 1),
          "title", "#" + (StringUtils.hasText(badge) ? badge : "社区内容") + " · " + title,
          "count", (StringUtils.hasText(comments) ? comments : "0") + " 条评论"
      ));
    }

    return topics;
  }

  private String resolveContentLink(Map<String, Object> card) {
    String rawTo = objectString(card.get("to"));
    if (StringUtils.hasText(rawTo)) {
      return rawTo;
    }

    String rawId = objectString(card.get("id"));
    if (StringUtils.hasText(rawId)) {
      return "/article/" + rawId;
    }

    return "/";
  }

  private long countActiveUsers() {
    QueryWrapper<User> queryWrapper = new QueryWrapper<>();
    queryWrapper.eq("is_deleted", 0);
    Long total = userMapper.selectCount(queryWrapper);
    return total == null ? 0L : total;
  }

  private long countPublishedArticles() {
    QueryWrapper<Article> queryWrapper = new QueryWrapper<>();
    queryWrapper.eq("is_deleted", 0).eq("is_draft", 0);
    return articleService.count(queryWrapper);
  }

  private long countPublishedCreators() {
    QueryWrapper<Article> queryWrapper = new QueryWrapper<>();
    queryWrapper.select("user_id")
        .eq("is_deleted", 0)
        .eq("is_draft", 0)
        .isNotNull("user_id")
        .groupBy("user_id");
    return articleService.list(queryWrapper).size();
  }

  private long countTotalComments() {
    Long total = commentMapper.selectCount(new QueryWrapper<>());
    return total == null ? 0L : total;
  }

  private Map<Long, Integer> countCommentTotals(List<Article> articles) {
    Map<Long, Integer> commentCountMap = new HashMap<>();
    if (articles == null || articles.isEmpty()) {
      return commentCountMap;
    }

    for (Article article : articles) {
      Long articleId = article == null ? null : article.getId();
      if (articleId == null || articleId <= 0) {
        continue;
      }

      QueryWrapper<Comment> queryWrapper = new QueryWrapper<>();
      queryWrapper.eq("article_id", articleId);
      Long total = commentMapper.selectCount(queryWrapper);
      commentCountMap.put(articleId, total == null ? 0 : total.intValue());
    }

    return commentCountMap;
  }

  private int resolveCommentCount(Article article, Map<Long, Integer> commentCountMap) {
    if (article == null || article.getId() == null || commentCountMap == null) {
      return 0;
    }
    return Math.max(0, commentCountMap.getOrDefault(article.getId(), 0));
  }

  private User resolveUser(Long userId) {
    User user = userMapper.selectById(userId);
    if (user != null) {
      return user;
    }

    User fallback = new User();
    fallback.setId(userId);
    fallback.setNickname("智学体验官");
    fallback.setBio("专注 AI 学习、创作与社区协作。");
    fallback.setOccupation("内容创作者");
    fallback.setSchool("SmartLearning");
    fallback.setFollowCount(1200);
    fallback.setFollowerCount(45800);
    fallback.setLikedCollectCount(8400);
    return fallback;
  }

  private Map<String, Object> buildProfile(User user, UserStatsDto stats, boolean ownerView) {
    Map<String, Object> profile = new LinkedHashMap<>();
    profile.put("userId", user == null ? null : user.getId());
    profile.put("nickname", displayName(user));
    profile.put("avatar", user == null ? "" : stringValue(user.getAvatar()));
    profile.put("badge", ownerView ? "智慧学者" : "社区作者");
    profile.put("highlight", ownerView ? "Prompt 大师" : "视频实验者");
    profile.put("headline", resolveHeadline(user));
    profile.put("bio", resolveBio(user));
    profile.put("location", resolveLocation(user));
    profile.put("occupation", StringUtils.hasText(user.getOccupation()) ? user.getOccupation() : "内容创作者");
    profile.put("level", "LV." + Math.max(18, (stats.getArticleCount() == null ? 0 : stats.getArticleCount()) + 18));
    profile.put("stats", List.of(
        Map.of("label", "关注", "value", compactNumber(stats.getFollowingCount())),
        Map.of("label", "粉丝", "value", compactNumber(stats.getFollowerCount())),
        Map.of("label", "获赞", "value", compactNumber(stats.getTotalLikes()))
    ));
    return profile;
  }

  private Map<String, Object> buildProfileSettingsProfile(User user, UserStatsDto stats) {
    Map<String, Object> profile = new LinkedHashMap<>(buildProfile(user, stats, true));
    profile.put("username", stringValue(user.getUsername()));
    profile.put("gender", normalizeGenderLabel(user.getGender()));
    profile.put("birthday", user.getBirthday() == null ? "" : user.getBirthday().toString());
    profile.put("province", stringValue(user.getProvince()));
    profile.put("city", stringValue(user.getCity()));
    profile.put("district", stringValue(user.getDistrict()));
    profile.put("email", stringValue(user.getEmail()));
    profile.put("usernameLastModifiedAt", dateTimeValue(user.getUsernameLastModifiedAt()));
    profile.put("nicknameLastModifiedAt", dateTimeValue(user.getNicknameLastModifiedAt()));
    profile.put("usernameNextEditableAt", resolveNextEditableDate(user.getUsernameLastModifiedAt(), 365));
    profile.put("nicknameNextEditableAt", resolveNextEditableDate(user.getNicknameLastModifiedAt(), 7));
    return profile;
  }

  private List<Map<String, Object>> buildArticleCards(
      List<Article> articles,
      String ownerName,
      Map<Long, Integer> commentCountMap,
      boolean includeReviewStatus) {
    List<Map<String, Object>> cards = new ArrayList<>();
    for (Article article : articles) {
      User author = article.getUserId() == null ? null : userMapper.selectById(article.getUserId());
      String coverUrl = StringUtils.hasText(article.getCoverUrl()) ? article.getCoverUrl() : stringValue(article.getCover());
      int commentCount = resolveCommentCount(article, commentCountMap);
      Map<String, Object> card = new LinkedHashMap<>();
      card.put("key", "article-" + article.getId());
      card.put("id", article.getId());
      card.put("to", "/article/" + article.getId());
      card.put("tone", resolveTone(article));
      card.put("accent", resolveTone(article));
      card.put("category", resolveCategory(article));
      card.put("badge", resolveCategory(article));
      card.put("title", StringUtils.hasText(article.getTitle()) ? article.getTitle() : ownerName + " 的最新内容");
      card.put("description", resolveExcerpt(article));
      card.put("summary", resolveExcerpt(article));
      card.put("author", displayName(author));
      card.put("authorId", author == null ? null : author.getId());
      card.put("authorAvatar", author == null ? "" : stringValue(author.getAvatar()));
      card.put("contentType", article.getContentType());
      card.put("mediaType", article.getMediaType());
      card.put("mediaUrl", article.getMediaUrl());
      card.put("videoUrl", article.getVideoUrl());
      card.put("coverUrl", coverUrl);
      card.put("cover", coverUrl);
      card.put("stats", List.of(
          compactNumber(article.getLikeCount()) + " 点赞",
          compactNumber(commentCount) + " 评论"
      ));
      card.put("likeCount", article.getLikeCount() == null ? 0 : article.getLikeCount());
      card.put("likes", compactNumber(article.getLikeCount()));
      card.put("commentCount", commentCount);
      card.put("comments", commentCount);
      card.put("time", formatRelativeTime(article.getCreateTime()));
      if (includeReviewStatus) {
        card.put("reviewStatus", resolveReviewStatus(article));
        card.put("reviewStatusLabel", resolveReviewStatusLabel(article));
        card.put("reviewStatusTone", resolveReviewStatusTone(article));
      }
      cards.add(card);
    }
    return cards;
  }

  private List<Map<String, Object>> defaultHomeFeed() {
    return List.of(
        Map.of(
            "key", "home-article-1",
            "tone", "primary",
            "category", "深度解析",
            "title", "如何用 GPT 协作完成一篇结构清晰的学习笔记",
            "description", "把检索、提纲、改写和自我纠错串成稳定模板，适合课程复盘和论文预研。",
            "stats", List.of("2.4k 点赞", "156 评论"),
            "time", "1 小时前",
            "author", "苏格拉底AI",
            "badge", "学术专精",
            "accent", "primary"
        ),
        Map.of(
            "key", "home-article-2",
            "tone", "orange",
            "category", "视频创作",
            "title", "视频发布前的 5 个封面思路，让点击率先赢一半",
            "description", "从钩子文案、镜头信息到标题分层，适合教育类与 AI 创作类短视频。",
            "stats", List.of("1.8k 点赞", "89 评论"),
            "time", "今天",
            "author", "影像实验室",
            "badge", "视频创作",
            "accent", "orange"
        ),
        Map.of(
            "key", "home-article-3",
            "tone", "cyan",
            "category", "社区热议",
            "title", "本周社区热议：本地模型部署如何从能跑走向可用",
            "description", "硬件预算、推理速度和知识库配置如何平衡，社区整理了一套极简决策清单。",
            "stats", List.of("926 点赞", "74 评论"),
            "time", "专题",
            "author", "系统玩家",
            "badge", "社区热议",
            "accent", "cyan"
        )
    );
  }

  private List<Map<String, Object>> defaultModelCards() {
    return List.of(
        Map.of(
            "key", "model-1",
            "to", "/creator/article",
            "tone", "primary",
            "title", "视频标题优化器",
            "description", "输入主题与受众，输出 3 种风格的视频标题和开头钩子。",
            "meta", "最近运行 128 次"
        ),
        Map.of(
            "key", "model-2",
            "to", "/ai-tools",
            "tone", "cyan",
            "title", "学习路线重规划助手",
            "description", "根据剩余时间和目标难度自动调整每周学习节奏。",
            "meta", "最近运行 74 次"
        )
    );
  }

  private Map<String, Object> toHomeCard(Article article, Map<Long, Integer> commentCountMap) {
    User author = article.getUserId() == null ? null : userMapper.selectById(article.getUserId());
    String coverUrl = StringUtils.hasText(article.getCoverUrl()) ? article.getCoverUrl() : stringValue(article.getCover());
    int commentCount = resolveCommentCount(article, commentCountMap);
    Map<String, Object> card = new LinkedHashMap<>();
    card.put("key", "home-article-" + article.getId());
    card.put("id", article.getId());
    card.put("tone", resolveTone(article));
    card.put("category", resolveCategory(article));
    card.put("title", StringUtils.hasText(article.getTitle()) ? article.getTitle() : "社区推荐内容");
    card.put("description", resolveExcerpt(article));
    card.put("summary", resolveExcerpt(article));
    card.put("stats", List.of(
        compactNumber(article.getLikeCount()) + " 点赞",
        compactNumber(commentCount) + " 评论"
    ));
    card.put("likes", compactNumber(article.getLikeCount()));
    card.put("commentCount", commentCount);
    card.put("comments", compactNumber(commentCount));
    card.put("time", formatRelativeTime(article.getCreateTime()));
    card.put("author", displayName(author));
    card.put("authorId", author == null ? null : author.getId());
    card.put("authorAvatar", author == null ? "" : stringValue(author.getAvatar()));
    card.put("contentType", article.getContentType());
    card.put("mediaType", article.getMediaType());
    card.put("mediaUrl", article.getMediaUrl());
    card.put("videoUrl", article.getVideoUrl());
    card.put("coverUrl", coverUrl);
    card.put("cover", coverUrl);
    card.put("badge", resolveCategory(article));
    card.put("accent", resolveTone(article));
    return card;
  }

  private String resolveTone(Article article) {
    String type = article.getContentType();
    if (!StringUtils.hasText(type)) {
      type = article.getMediaType();
    }
    if ("video".equalsIgnoreCase(type)) {
      return "orange";
    }
    if ("ai_article".equalsIgnoreCase(type) || "tool".equalsIgnoreCase(type)) {
      return "cyan";
    }
    return "primary";
  }

  private String resolveCategory(Article article) {
    String type = article.getContentType();
    if (!StringUtils.hasText(type)) {
      type = article.getMediaType();
    }
    if ("video".equalsIgnoreCase(type)) {
      return "视频创作";
    }
    if ("ai_article".equalsIgnoreCase(type)) {
      return "AI 写作";
    }
    return "深度解析";
  }

  private String resolveExcerpt(Article article) {
    if (StringUtils.hasText(article.getExcerpt())) {
      return article.getExcerpt();
    }
    if (StringUtils.hasText(article.getSummaryAi())) {
      return article.getSummaryAi();
    }

    String content = article.getContent() == null ? "" : article.getContent().trim();
    if (!StringUtils.hasText(content)) {
      return "这条内容正在等待更完整的摘要数据。";
    }
    return content.length() <= 88 ? content : content.substring(0, 88) + "...";
  }

  private String resolveReviewStatus(Article article) {
    int auditStatus = article == null || article.getIsDraft() == null
        ? AUDIT_STATUS_APPROVED
        : article.getIsDraft();

    if (auditStatus == AUDIT_STATUS_PENDING) {
      return "pending";
    }
    if (auditStatus == AUDIT_STATUS_DRAFT) {
      return "draft";
    }
    if (auditStatus == AUDIT_STATUS_REJECTED) {
      return "rejected";
    }
    return "approved";
  }

  private String resolveReviewStatusLabel(Article article) {
    String reviewStatus = resolveReviewStatus(article);
    if ("pending".equals(reviewStatus)) {
      return "待审核";
    }
    if ("draft".equals(reviewStatus)) {
      return "草稿";
    }
    if ("rejected".equals(reviewStatus)) {
      return "已驳回";
    }
    return "已公开";
  }

  private String resolveReviewStatusTone(Article article) {
    String reviewStatus = resolveReviewStatus(article);
    if ("pending".equals(reviewStatus)) {
      return "amber";
    }
    if ("draft".equals(reviewStatus)) {
      return "slate";
    }
    if ("rejected".equals(reviewStatus)) {
      return "rose";
    }
    return "emerald";
  }

  private List<String> buildInterestTags(User user, List<Article> articles) {
    Set<String> tags = new LinkedHashSet<>();

    if (StringUtils.hasText(user.getOccupation())) {
      String occupation = user.getOccupation().toLowerCase();
      if (occupation.contains("ai") || occupation.contains("模型")) {
        tags.add("Generative AI");
      }
      if (occupation.contains("视频") || occupation.contains("导演")) {
        tags.add("视频创作");
      }
      if (occupation.contains("老师") || occupation.contains("教育")) {
        tags.add("学习设计");
      }
    }

    for (Article article : articles) {
      String tone = resolveTone(article);
      if ("orange".equals(tone)) {
        tags.add("视频创作");
      } else if ("cyan".equals(tone)) {
        tags.add("AI 写作");
      } else {
        tags.add("知识分享");
      }
    }

    if (tags.size() < 5) {
      tags.add("Prompt Engineering");
    }
    if (tags.size() < 5) {
      tags.add("学习设计");
    }
    if (tags.size() < 5) {
      tags.add("社区协作");
    }
    if (tags.size() < 5) {
      tags.add("知识管理");
    }

    return new ArrayList<>(tags).subList(0, Math.min(5, tags.size()));
  }

  private List<Map<String, Object>> buildAchievements(UserStatsDto stats, boolean ownerView) {
    List<Map<String, Object>> items = new ArrayList<>();

    int articleCount = safeInt(stats.getArticleCount());
    int totalLikes = safeInt(stats.getTotalLikes());
    int followerCount = safeInt(stats.getFollowerCount());
    int followingCount = safeInt(stats.getFollowingCount());

    items.add(Map.of(
        "title", articleCount > 0 ? "稳定输出" : "内容起步中",
        "description", articleCount > 0
            ? "已累计发布 " + compactNumber(articleCount) + " 篇内容"
            : "发布第一篇内容后，这里会开始记录你的创作里程碑。",
        "icon", articleCount > 0 ? "edit_note" : "rocket_launch"
    ));
    items.add(Map.of(
        "title", totalLikes > 0 ? "社区回响" : "等待互动",
        "description", totalLikes > 0
            ? "累计获得 " + compactNumber(totalLikes) + " 次点赞认可"
            : "当你的内容开始被点赞和讨论，这里会自动更新社区回响。",
        "icon", totalLikes > 0 ? "favorite" : "chat_bubble"
    ));
    items.add(Map.of(
        "title", (followerCount + followingCount) > 0 ? "协作连接" : "准备连接",
        "description", (followerCount + followingCount) > 0
            ? (ownerView
                ? "已与 " + compactNumber(followerCount + followingCount) + " 位伙伴建立关注关系"
                : "公开主页已沉淀 " + compactNumber(followerCount) + " 位关注者")
            : "开始关注作者、加入小组或发起私信后，会逐步形成你的协作网络。",
        "icon", (followerCount + followingCount) > 0 ? "groups" : "hub"
    ));

    return items;
  }

  private List<Map<String, Object>> buildSecurityCards(User user) {
    return List.of(
        Map.of(
            "key", "email",
            "title", "绑定邮箱",
            "detail", StringUtils.hasText(user.getEmail()) ? maskEmail(user.getEmail()) : "暂未绑定邮箱",
            "icon", "mail",
            "actionLabel", StringUtils.hasText(user.getEmail()) ? "查看邮箱" : "去绑定"
        ),
        Map.of(
            "key", "password",
            "title", "账号密码",
            "detail", StringUtils.hasText(user.getPassword()) ? "已设置登录密码" : "建议尽快设置登录密码",
            "icon", "lock",
            "actionLabel", "查看建议"
        ),
        Map.of(
            "key", "devices",
            "title", "登录设备管理",
            "detail", "当前版本暂未开放历史设备列表",
            "icon", "devices",
            "actionLabel", "查看说明"
        )
    );
  }

  private Map<String, Object> buildSecurityPanels(User user) {
    Map<String, Object> panels = new LinkedHashMap<>();

    panels.put("email", Map.of(
        "title", "邮箱绑定管理",
        "status", StringUtils.hasText(user.getEmail()) ? "已绑定主邮箱" : "暂未绑定邮箱",
        "summary", "用于登录提醒、找回密码和系统通知，当前直接展示账号中已保存的邮箱信息。",
        "facts", List.of(
            Map.of("label", "当前邮箱", "value", StringUtils.hasText(user.getEmail()) ? maskEmail(user.getEmail()) : "暂未绑定"),
            Map.of("label", "通知用途", "value", "登录提醒 / 找回密码 / 系统通知"),
            Map.of("label", "建议频率", "value", "每 90 天校验一次可用性")
        ),
        "note", "邮箱验证码、解绑确认等更细的安全流程后续补齐后，会继续挂在这一块。"
    ));
    panels.put("password", Map.of(
        "title", "账号密码管理",
        "status", StringUtils.hasText(user.getPassword()) ? "已设置登录密码" : "建议尽快设置密码",
        "summary", "当前优先同步账号是否已设置密码以及基础安全建议，避免页面继续展示假时间和假等级。",
        "facts", List.of(
            Map.of("label", "当前状态", "value", StringUtils.hasText(user.getPassword()) ? "已设置登录密码" : "当前尚未检测到可用密码"),
            Map.of("label", "安全建议", "value", "大小写 + 数字 + 特殊字符"),
            Map.of("label", "资料更新", "value", user.getUpdateTime() == null ? "暂无记录" : formatRelativeTime(user.getUpdateTime()))
        ),
        "note", "真正的密码重置、历史密码校验和二次验证接口补齐后，这里会继续承接完整的密码操作流。"
    ));
    panels.put("devices", Map.of(
        "title", "登录设备管理",
        "status", "当前暂不提供历史设备列表",
        "summary", "现阶段优先提供真实能力边界说明，不再展示虚构的设备数量和离线记录。",
        "facts", List.of(
            Map.of("label", "当前支持", "value", "保留当前登录会话"),
            Map.of("label", "风险提醒", "value", "发现异常登录时尽快修改密码"),
            Map.of("label", "后续能力", "value", "设备列表 / 一键下线 / 异地提醒")
        ),
        "note", "设备审计与历史会话接口尚未开放，后续补齐后可直接替换这里的说明面板。"
    ));

    return panels;
  }

  private String resolveHeadline(User user) {
    if (StringUtils.hasText(user.getOccupation())) {
      return user.getOccupation();
    }
    if (StringUtils.hasText(user.getBio())) {
      return user.getBio();
    }
    return "专注知识型视频表达与 AI 创作流程拆解";
  }

  private String resolveBio(User user) {
    if (StringUtils.hasText(user.getBio())) {
      return user.getBio();
    }
    return "喜欢把复杂内容讲得更清楚，也会把学习与创作流程整理成可复用的方法。";
  }

  private String resolveLocation(User user) {
    if (StringUtils.hasText(user.getCity())) {
      return user.getCity();
    }
    if (StringUtils.hasText(user.getProvince())) {
      return user.getProvince();
    }
    if (StringUtils.hasText(user.getCountry())) {
      return user.getCountry();
    }
    return "";
  }

  private String normalizeGenderLabel(String value) {
    if (!StringUtils.hasText(value)) {
      return "保密";
    }
    String raw = value.trim().toLowerCase();
    if ("male".equals(raw) || "男".equals(raw)) {
      return "男";
    }
    if ("female".equals(raw) || "女".equals(raw)) {
      return "女";
    }
    return "保密";
  }

  private String maskEmail(String email) {
    if (!StringUtils.hasText(email)) {
      return "暂未绑定";
    }

    int atIndex = email.indexOf('@');
    if (atIndex <= 1) {
      return email;
    }
    return email.substring(0, 1) + "***" + email.substring(atIndex - 1);
  }

  private String stringValue(String value) {
    return value == null ? "" : value;
  }

  private String dateTimeValue(LocalDateTime value) {
    return value == null ? "" : value.toString();
  }

  private String resolveNextEditableDate(LocalDateTime lastModifiedAt, int cooldownDays) {
    LocalDateTime nextEditableAt = lastModifiedAt == null
        ? LocalDateTime.now()
        : lastModifiedAt.plusDays(cooldownDays);
    return nextEditableAt.toLocalDate().toString();
  }

  private String objectString(Object value) {
    return value == null ? "" : String.valueOf(value);
  }

  private int safeInt(Number value) {
    return value == null ? 0 : value.intValue();
  }

  private String formatRelativeTime(LocalDateTime createTime) {
    if (createTime == null) {
      return "刚刚";
    }
    Duration duration = Duration.between(createTime, LocalDateTime.now());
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

  private String displayName(User user) {
    if (user == null) {
      return "智学体验官";
    }
    if (StringUtils.hasText(user.getNickname())) {
      return user.getNickname();
    }
    if (StringUtils.hasText(user.getUsername())) {
      return user.getUsername();
    }
    return "智学体验官";
  }

  private String compactNumber(Number value) {
    long raw = value == null ? 0L : value.longValue();
    if (raw >= 10000) {
      return String.format("%.1fw", raw / 10000.0);
    }
    if (raw >= 1000) {
      return String.format("%.1fk", raw / 1000.0);
    }
    return String.valueOf(raw);
  }

  private static final class HomePreferenceProfile {
    private final Map<String, Double> interestTagWeights = new LinkedHashMap<>();
    private final Map<String, Double> typeWeights = new LinkedHashMap<>();
    private final Map<String, Double> dwellTagWeights = new LinkedHashMap<>();
    private final Map<String, Double> dwellTypeWeights = new LinkedHashMap<>();
    private final Set<String> collectTagSignals = new LinkedHashSet<>();
    private final Set<String> likeTagSignals = new LinkedHashSet<>();
    private final Set<Long> collectedArticleIds = new LinkedHashSet<>();
    private final Set<Long> likedArticleIds = new LinkedHashSet<>();
  }

  private static final class ArticleScore {
    private final Article article;
    private final double totalScore;

    private ArticleScore(Article article, double totalScore) {
      this.article = article;
      this.totalScore = totalScore;
    }
  }

  private static final class HomeFeedResult {
    private final List<Article> articles;
    private final Map<Long, Integer> commentCountMap;
    private final Long nextLastId;

    private HomeFeedResult(List<Article> articles, Map<Long, Integer> commentCountMap, Long nextLastId) {
      this.articles = articles;
      this.commentCountMap = commentCountMap;
      this.nextLastId = nextLastId;
    }
  }

  private static final class ArticlePageResult {
    private final List<Article> articles;
    private final long total;

    private ArticlePageResult(List<Article> articles, long total) {
      this.articles = articles;
      this.total = total;
    }
  }
}
