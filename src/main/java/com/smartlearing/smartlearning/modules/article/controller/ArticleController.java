package com.smartlearing.smartlearning.modules.article.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.smartlearing.smartlearning.modules.admin.service.AdminRealtimeService;
import com.smartlearing.smartlearning.modules.admin.service.SystemSettingsRuntimeService;
import com.smartlearing.smartlearning.modules.article.param.ArticleCreateRequest;
import com.smartlearing.smartlearning.modules.article.entity.Article;
import com.smartlearing.smartlearning.modules.article.service.ArticleService;
import com.smartlearing.smartlearning.modules.article.service.ArticleAssistantService;
import com.smartlearing.smartlearning.modules.user.service.UserExperienceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;
import org.springframework.util.StringUtils;

import com.smartlearing.smartlearning.modules.user.entity.User;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * 文件说明：文章模块控制器，负责该模块的接口入口与请求编排。
 */
@Tag(name = "文章")
@RestController
@RequestMapping("/api/article")
public class ArticleController {

  private static final int ARTICLE_STATUS_PUBLISHED = 0;
  private static final int ARTICLE_STATUS_PENDING_REVIEW = 1;
  private static final int ARTICLE_STATUS_DRAFT = 2;
  private static final int ARTICLE_STATUS_REJECTED = 3;
  private static final Pattern SUMMARY_MARKDOWN_IMAGE_PATTERN = Pattern.compile("!\\[[^\\]]*\\]\\([^\\)]*\\)");
  private static final Pattern SUMMARY_HTML_IMAGE_PATTERN = Pattern.compile("<img\\b[^>]*>", Pattern.CASE_INSENSITIVE);
  private static final Pattern SUMMARY_EMPTY_HTML_BLOCK_PATTERN = Pattern.compile(
      "<(p|div|figure|section|span)\\b[^>]*>\\s*</\\1>",
      Pattern.CASE_INSENSITIVE
  );

  private final ArticleService articleService;
  private final ArticleAssistantService articleAssistantService;
  private final com.smartlearing.smartlearning.modules.tag.dao.ArticleTagMapper articleTagMapper;
  private final com.smartlearing.smartlearning.modules.tag.dao.TagMapper tagMapper;
  private final com.smartlearing.smartlearning.modules.article.dao.ArticleLikeMapper articleLikeMapper;
  private final com.smartlearing.smartlearning.modules.article.dao.ArticleCollectMapper articleCollectMapper;
  private final com.smartlearing.smartlearning.modules.article.dao.UserEventMapper userEventMapper;
  private final com.smartlearing.smartlearning.modules.article.dao.ArticleShareMapper articleShareMapper;
  private final com.smartlearing.smartlearning.modules.notification.service.NotificationService notificationService;
  private final AdminRealtimeService adminRealtimeService;
  private final com.smartlearing.smartlearning.modules.user.dao.UserMapper userMapper;
  private final com.smartlearing.smartlearning.modules.user.dao.UserFollowMapper userFollowMapper;
  private final com.smartlearing.smartlearning.modules.comment.dao.CommentMapper commentMapper;
  private final UserExperienceService userExperienceService;
  private final SystemSettingsRuntimeService systemSettingsRuntimeService;

  public ArticleController(ArticleService articleService,
      com.smartlearing.smartlearning.modules.tag.dao.ArticleTagMapper articleTagMapper,
      com.smartlearing.smartlearning.modules.tag.dao.TagMapper tagMapper,
      com.smartlearing.smartlearning.modules.article.dao.ArticleLikeMapper articleLikeMapper,
      com.smartlearing.smartlearning.modules.article.dao.ArticleCollectMapper articleCollectMapper,
      com.smartlearing.smartlearning.modules.article.dao.UserEventMapper userEventMapper,
      com.smartlearing.smartlearning.modules.article.dao.ArticleShareMapper articleShareMapper,
      com.smartlearing.smartlearning.modules.notification.service.NotificationService notificationService,
      AdminRealtimeService adminRealtimeService,
      com.smartlearing.smartlearning.modules.user.dao.UserMapper userMapper,
      com.smartlearing.smartlearning.modules.user.dao.UserFollowMapper userFollowMapper,
      com.smartlearing.smartlearning.modules.comment.dao.CommentMapper commentMapper,
      ArticleAssistantService articleAssistantService,
      UserExperienceService userExperienceService,
      SystemSettingsRuntimeService systemSettingsRuntimeService) {
    this.articleService = articleService;
    this.articleTagMapper = articleTagMapper;
    this.tagMapper = tagMapper;
    this.articleLikeMapper = articleLikeMapper;
    this.articleCollectMapper = articleCollectMapper;
    this.userEventMapper = userEventMapper;
    this.articleShareMapper = articleShareMapper;
    this.notificationService = notificationService;
    this.adminRealtimeService = adminRealtimeService;
    this.userMapper = userMapper;
    this.userFollowMapper = userFollowMapper;
    this.commentMapper = commentMapper;
    this.articleAssistantService = articleAssistantService;
    this.userExperienceService = userExperienceService;
    this.systemSettingsRuntimeService = systemSettingsRuntimeService;
  }

  // ---------- 标签与展示辅助方法 ----------
  // 统一去掉用户输入里的 # 前缀，并限制标签长度，避免脏数据落库。
  // 规整标签名文本，统一去掉井号和空白字符。
  private String normalizeTagName(String rawName) {
    String normalized = rawName == null ? "" : rawName.trim();
    while (normalized.startsWith("#")) {
      normalized = normalized.substring(1).trim();
    }
    if (normalized.length() > 30) {
      normalized = normalized.substring(0, 30);
    }
    return normalized;
  }

  // 标签可能来自手输或正文提取；这里先查再插，顺便兼容并发插入场景。
  // 按标签名查询或创建标签，并返回标签 ID。
  private Long upsertTagByName(String rawName) {
    String name = normalizeTagName(rawName);
    if (!StringUtils.hasText(name)) {
      return null;
    }

    com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<com.smartlearing.smartlearning.modules.tag.entity.Tag> qw = new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<>();
    qw.eq("name", name);
    com.smartlearing.smartlearning.modules.tag.entity.Tag existed = tagMapper.selectOne(qw);
    if (existed != null) {
      return existed.getId();
    }

    com.smartlearing.smartlearning.modules.tag.entity.Tag t = new com.smartlearing.smartlearning.modules.tag.entity.Tag();
    t.setName(name);
    try {
      tagMapper.insert(t);
      return t.getId();
    } catch (Exception ignored) {
      com.smartlearing.smartlearning.modules.tag.entity.Tag concurrent = tagMapper.selectOne(qw);
      return concurrent != null ? concurrent.getId() : null;
    }
  }

  // 合并显式传入的 tagIds、tagNames，以及从标题/正文中提取出的 hashtag。
  // 合并显式标签与正文话题标签，得到最终应绑定的标签集合。
  private java.util.Set<Long> mergeTagIdsAndNames(ArticleCreateRequest req, String title, String content) {
    java.util.Set<Long> tagIdSet = new java.util.HashSet<>();
    if (req.getTagIds() != null) {
      for (Long tagId : req.getTagIds()) {
        if (tagId != null && tagId > 0) {
          tagIdSet.add(tagId);
        }
      }
    }

    java.util.Set<String> tagNames = new java.util.LinkedHashSet<>();
    if (req.getTagNames() != null) {
      for (String name : req.getTagNames()) {
        String normalized = normalizeTagName(name);
        if (StringUtils.hasText(normalized)) {
          tagNames.add(normalized);
        }
      }
    }
    tagNames.addAll(extractHashtags(title, content));

    for (String name : tagNames) {
      Long tagId = upsertTagByName(name);
      if (tagId != null) {
        tagIdSet.add(tagId);
      }
    }
    return tagIdSet;
  }

  // 查询文章关联的标签名称列表。
  private java.util.List<String> getArticleTagNames(Long articleId) {
    if (articleId == null) {
      return java.util.Collections.emptyList();
    }

    com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<com.smartlearing.smartlearning.modules.tag.entity.ArticleTag> atQw = new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<>();
    atQw.eq("article_id", articleId).orderByAsc("id");
    java.util.List<com.smartlearing.smartlearning.modules.tag.entity.ArticleTag> links = articleTagMapper.selectList(atQw);
    if (links == null || links.isEmpty()) {
      return java.util.Collections.emptyList();
    }

    java.util.LinkedHashSet<Long> tagIds = new java.util.LinkedHashSet<>();
    for (com.smartlearing.smartlearning.modules.tag.entity.ArticleTag link : links) {
      if (link.getTagId() != null) {
        tagIds.add(link.getTagId());
      }
    }
    if (tagIds.isEmpty()) {
      return java.util.Collections.emptyList();
    }

    java.util.Map<Long, String> tagMap = new java.util.HashMap<>();
    java.util.List<com.smartlearing.smartlearning.modules.tag.entity.Tag> tags = tagMapper.selectBatchIds(tagIds);
    if (tags != null) {
      for (com.smartlearing.smartlearning.modules.tag.entity.Tag tag : tags) {
        if (tag != null && tag.getId() != null && StringUtils.hasText(tag.getName())) {
          tagMap.put(tag.getId(), tag.getName());
        }
      }
    }

    java.util.List<String> names = new java.util.ArrayList<>();
    for (Long tagId : tagIds) {
      String name = tagMap.get(tagId);
      if (StringUtils.hasText(name)) {
        names.add(name);
      }
    }
    return names;
  }

  // 统一补齐标签、点赞、收藏、评论、分享等前端详情页所需的聚合字段。
  // 为单篇文章补齐作者、标签、互动状态等展示字段。
  private void enrichArticleMeta(Article article) {
    if (article == null) {
      return;
    }

    ensureContentShape(article);

    if (article.getUserId() != null) {
      User u = userMapper.selectById(article.getUserId());
      if (u != null) {
        article.setAuthorName(u.getNickname() != null ? u.getNickname() : u.getUsername());
        article.setAuthorAvatar(u.getAvatar());
      }
    }

    article.setTags(getArticleTagNames(article.getId()));

    if (article.getId() != null) {
      com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<com.smartlearing.smartlearning.modules.comment.entity.Comment> commentQw = new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<>();
      commentQw.eq("article_id", article.getId());
      long commentCount = commentMapper.selectCount(commentQw);
      article.setCommentCount((int) commentCount);
    } else {
      article.setCommentCount(0);
    }
  }

  // 列表接口复用单篇补齐逻辑，避免 feed 和详情页字段不一致。
  // 为文章列表批量补齐展示所需的扩展元信息。
  private void enrichArticleMeta(java.util.List<Article> articles) {
    if (articles == null || articles.isEmpty()) {
      return;
    }
    for (Article article : articles) {
      enrichArticleMeta(article);
    }
  }

  // 发帖前先校验当前用户是否存在且未被封禁。
  // 在发文、编辑等写操作前校验用户是否可写入。
  private void ensureUserCanWrite(Long userId) {
    if (userId == null || userId <= 0) {
      throw new IllegalArgumentException("Invalid request");
    }
    User current = userMapper.selectById(userId);
    if (current != null && current.getStatus() != null && current.getStatus() == 0) {
      throw new RuntimeException("Your account is banned");
    }
  }
  // 从认证信息中解析当前登录用户 ID。
  private Long resolveCurrentUserId(Authentication auth) {
    if (auth == null || auth.getPrincipal() == null) {
      return 0L;
    }
    try {
      return Long.parseLong(String.valueOf(auth.getPrincipal()));
    } catch (NumberFormatException ignored) {
      return 0L;
    }
  }
  // 判断当前认证主体是否具备管理员权限。
  private boolean isAdmin(Authentication auth) {
    if (auth == null || auth.getAuthorities() == null) {
      return false;
    }
    return auth.getAuthorities().stream()
        .anyMatch(authority -> "ROLE_ADMIN".equals(authority.getAuthority()));
  }
  // 统一判断文章逻辑删除状态。
  private boolean isDeleted(Integer isDeleted) {
    return isDeleted != null && isDeleted == 1;
  }
  // 判断当前用户是否有权访问该文章，包括作者本人和管理员场景。
  private boolean canAccessArticle(Article article, Authentication auth) {
    if (article == null || isDeleted(article.getIsDeleted())) {
      return false;
    }
    if (Objects.equals(article.getIsDraft(), ARTICLE_STATUS_PUBLISHED)) {
      return true;
    }
    Long userId = resolveCurrentUserId(auth);
    if (userId > 0 && Objects.equals(userId, article.getUserId())) {
      return true;
    }
    return isAdmin(auth);
  }
  // 根据保存草稿、发布和审核策略决定文章提交状态。
  private int resolveSubmitStatus(ArticleCreateRequest req, Article article) {
    boolean requestDraft = Boolean.TRUE.equals(req.getSaveAsDraft())
        || (req.getIsDraft() != null && req.getIsDraft() != ARTICLE_STATUS_PUBLISHED);
    if (requestDraft) {
      return ARTICLE_STATUS_DRAFT;
    }
    ensureAuditKeywordsAllowed(article == null ? null : article.getTitle(), article == null ? null : article.getContent());
    return resolveAutoPublishStatus(article, resolveRequestedTagSignalCount(req, article));
  }

  private void ensureAuditKeywordsAllowed(String title, String content) {
    if (systemSettingsRuntimeService == null) {
      return;
    }
    SystemSettingsRuntimeService.RuntimeSettings settings = systemSettingsRuntimeService.resolve();
    if (settings == null || settings.auditKeywords() == null || settings.auditKeywords().isEmpty()) {
      return;
    }

    String haystack = ((title == null ? "" : title) + "\n" + (content == null ? "" : content)).toLowerCase();
    for (String keyword : settings.auditKeywords()) {
      if (!StringUtils.hasText(keyword)) {
        continue;
      }
      String normalizedKeyword = keyword.trim();
      if (haystack.contains(normalizedKeyword.toLowerCase())) {
        throw new IllegalArgumentException("内容命中审核关键词“" + normalizedKeyword + "”，请修改后再提交");
      }
    }
  }

  // 解析当前系统下发布文章应采用的默认状态码。
  private int resolvePublishStatus(Article article) {
    ensureAuditKeywordsAllowed(article == null ? null : article.getTitle(), article == null ? null : article.getContent());
    return resolveAutoPublishStatus(article, resolveStoredTagSignalCount(article));
  }

  private int resolveAutoPublishStatus(Article article, int tagSignalCount) {
    int score = calculateAutoReviewScore(article, tagSignalCount);
    int threshold = resolveAutoReviewThreshold();
    return score >= threshold ? ARTICLE_STATUS_PUBLISHED : ARTICLE_STATUS_PENDING_REVIEW;
  }

  private int resolveAutoReviewThreshold() {
    if (systemSettingsRuntimeService == null) {
      return 78;
    }
    SystemSettingsRuntimeService.RuntimeSettings settings = systemSettingsRuntimeService.resolve();
    if (settings == null) {
      return 78;
    }
    return Math.max(0, Math.min(100, settings.autoReviewThreshold()));
  }

  private int resolveRequestedTagSignalCount(ArticleCreateRequest req, Article article) {
    java.util.LinkedHashSet<String> names = new java.util.LinkedHashSet<>();
    if (req != null && req.getTagNames() != null) {
      for (String name : req.getTagNames()) {
        String normalized = normalizeTagName(name);
        if (StringUtils.hasText(normalized)) {
          names.add(normalized);
        }
      }
    }
    if (article != null) {
      names.addAll(extractHashtags(article.getTitle(), article.getContent()));
    }

    java.util.LinkedHashSet<Long> ids = new java.util.LinkedHashSet<>();
    if (req != null && req.getTagIds() != null) {
      for (Long tagId : req.getTagIds()) {
        if (tagId != null && tagId > 0) {
          ids.add(tagId);
        }
      }
    }
    return Math.min(5, names.size() + ids.size());
  }

  private int resolveStoredTagSignalCount(Article article) {
    if (article == null) {
      return 0;
    }
    java.util.LinkedHashSet<String> names = new java.util.LinkedHashSet<>(extractHashtags(article.getTitle(), article.getContent()));
    if (article.getId() != null) {
      names.addAll(getArticleTagNames(article.getId()));
    }
    return Math.min(5, names.size());
  }

  private int calculateAutoReviewScore(Article article, int tagSignalCount) {
    if (article == null) {
      return 0;
    }

    String title = article.getTitle() == null ? "" : article.getTitle().trim();
    String plainContent = stripSummaryMarkup(article.getContent());
    int titleLength = title.length();
    int contentLength = plainContent.length();
    int paragraphCount = countMeaningfulParagraphs(article.getContent());

    int score = 20;
    score += titleScore(titleLength);
    score += contentScore(contentLength);
    score += paragraphScore(paragraphCount);
    score += mediaScore(article);
    score += summaryScore(article);
    score += tagScore(tagSignalCount);
    score += qualityPolishBonus(article, tagSignalCount);
    score += richContentBonus(contentLength, paragraphCount);

    if (titleLength < 4) {
      score -= 10;
    }
    if (contentLength < 30) {
      score -= 18;
    }
    if (paragraphCount <= 1 && contentLength < 80) {
      score -= 6;
    }

    return Math.max(0, Math.min(100, score));
  }

  private int titleScore(int titleLength) {
    if (titleLength >= 14) {
      return 14;
    }
    if (titleLength >= 8) {
      return 10;
    }
    if (titleLength >= 4) {
      return 6;
    }
    return 0;
  }

  private int contentScore(int contentLength) {
    if (contentLength >= 600) {
      return 44;
    }
    if (contentLength >= 300) {
      return 36;
    }
    if (contentLength >= 150) {
      return 28;
    }
    if (contentLength >= 80) {
      return 20;
    }
    if (contentLength >= 30) {
      return 10;
    }
    return 0;
  }

  private int paragraphScore(int paragraphCount) {
    if (paragraphCount >= 5) {
      return 12;
    }
    if (paragraphCount >= 3) {
      return 8;
    }
    if (paragraphCount >= 2) {
      return 4;
    }
    return 0;
  }

  private int mediaScore(Article article) {
    boolean hasCover = StringUtils.hasText(article.getCoverUrl()) || StringUtils.hasText(article.getCover());
    boolean hasPrimaryMedia = StringUtils.hasText(article.getMediaUrl()) || StringUtils.hasText(article.getVideoUrl());
    boolean hasImages = StringUtils.hasText(article.getImagesJson());
    boolean videoLike = "video".equalsIgnoreCase(article.getContentType()) || "video".equalsIgnoreCase(article.getMediaType());

    int score = hasCover ? 6 : 0;
    if (videoLike && hasPrimaryMedia) {
      score += 8;
    } else if (hasImages) {
      score += 6;
    }
    return score;
  }

  private int summaryScore(Article article) {
    if (StringUtils.hasText(article.getSummaryAi())) {
      return 8;
    }
    String excerpt = stripSummaryMarkup(article.getExcerpt());
    return excerpt.length() >= 40 ? 6 : 0;
  }

  private int tagScore(int tagSignalCount) {
    if (tagSignalCount >= 3) {
      return 10;
    }
    if (tagSignalCount >= 1) {
      return 6;
    }
    return 0;
  }

  private int qualityPolishBonus(Article article, int tagSignalCount) {
    boolean hasCover = StringUtils.hasText(article.getCoverUrl()) || StringUtils.hasText(article.getCover());
    boolean hasPrimaryMedia = StringUtils.hasText(article.getMediaUrl()) || StringUtils.hasText(article.getVideoUrl());
    boolean hasImages = StringUtils.hasText(article.getImagesJson());
    boolean hasSummary = summaryScore(article) > 0;
    return hasCover && (hasSummary || hasPrimaryMedia || hasImages || tagSignalCount > 0) ? 6 : 0;
  }

  private int richContentBonus(int contentLength, int paragraphCount) {
    return contentLength >= 120 && paragraphCount >= 3 ? 10 : 0;
  }

  private int countMeaningfulParagraphs(String content) {
    if (!StringUtils.hasText(content)) {
      return 0;
    }
    String normalized = content.replace("\r\n", "\n").replace('\r', '\n');
    String[] segments = normalized.split("\\n+");
    int count = 0;
    for (String segment : segments) {
      if (StringUtils.hasText(stripSummaryMarkup(segment))) {
        count++;
      }
    }
    return count;
  }

  private String resolveContentType(ArticleCreateRequest req) {
    String explicit = req.getContentType();
    if (StringUtils.hasText(explicit)) {
      return explicit.trim();
    }

    String mediaType = req.getMediaType();
    if (!StringUtils.hasText(mediaType)) {
      return "article";
    }
    if ("video".equalsIgnoreCase(mediaType.trim())) {
      return "video";
    }
    return "article";
  }

  private String resolveVisibility(ArticleCreateRequest req) {
    return StringUtils.hasText(req.getVisibility()) ? req.getVisibility().trim() : "public";
  }

  private String resolveMediaUrl(ArticleCreateRequest req) {
    if (StringUtils.hasText(req.getMediaUrl())) {
      return req.getMediaUrl().trim();
    }
    return StringUtils.hasText(req.getVideoUrl()) ? req.getVideoUrl().trim() : null;
  }

  private String resolveCoverUrl(ArticleCreateRequest req) {
    if (StringUtils.hasText(req.getCoverUrl())) {
      return req.getCoverUrl().trim();
    }
    return StringUtils.hasText(req.getCover()) ? req.getCover().trim() : null;
  }

  private String resolveExcerpt(String requestedExcerpt, String content) {
    String excerpt = requestedExcerpt == null ? "" : requestedExcerpt.trim();
    if (!StringUtils.hasText(excerpt)) {
      String raw = content == null ? "" : content.trim();
      excerpt = raw.length() <= 120 ? raw : raw.substring(0, 120);
    }
    if (!StringUtils.hasText(excerpt)) {
      return "";
    }
    return excerpt.length() <= 120 ? excerpt : excerpt.substring(0, 120);
  }

  private String removeSummaryImages(String source) {
    String raw = source == null ? "" : source;
    String withoutMarkdownImages = SUMMARY_MARKDOWN_IMAGE_PATTERN.matcher(raw).replaceAll(" ");
    return SUMMARY_HTML_IMAGE_PATTERN.matcher(withoutMarkdownImages).replaceAll(" ");
  }

  private String normalizeSummaryWhitespace(String source) {
    return (source == null ? "" : source)
        .replace("\r\n", "\n")
        .replace("\r", "\n")
        .replaceAll("[ \\t]+\\n", "\n")
        .replaceAll("\\n[ \\t]+", "\n")
        .replaceAll("[ \\t]{2,}", " ")
        .replaceAll("\\n{3,}", "\n\n")
        .trim();
  }

  private String stripSummaryMarkup(String source) {
    return removeSummaryImages(source)
        .replaceAll("<[^>]+>", " ")
        .replaceAll("[#>*`~_-]", " ")
        .replaceAll("\\s+", " ")
        .trim();
  }

  private String sanitizeRequestedSummaryAi(String source) {
    String summary = removeSummaryImages(source);
    summary = SUMMARY_EMPTY_HTML_BLOCK_PATTERN.matcher(summary).replaceAll(" ");
    summary = normalizeSummaryWhitespace(summary);
    return StringUtils.hasText(stripSummaryMarkup(summary)) ? summary : "";
  }

  private String buildSummaryFallbackFromContent(String content) {
    String plainText = stripSummaryMarkup(content);
    if (!StringUtils.hasText(plainText)) {
      return "";
    }
    return plainText.length() <= 200 ? plainText : plainText.substring(0, 200);
  }

  private String resolvePublishStatusLabel(Integer submitStatus) {
    if (submitStatus == null) {
      return "published";
    }
    return switch (submitStatus) {
      case ARTICLE_STATUS_PENDING_REVIEW -> "pending_review";
      case ARTICLE_STATUS_DRAFT -> "draft";
      case ARTICLE_STATUS_REJECTED -> "rejected";
      default -> "published";
    };
  }

  // 当内容首次进入待审核队列时，广播给管理端触发即时刷新与提示。
  private void notifyAdminReviewQueueIfNeeded(Integer previousStatus, Integer nextStatus) {
    if (Objects.equals(nextStatus, ARTICLE_STATUS_PENDING_REVIEW)
        && !Objects.equals(previousStatus, ARTICLE_STATUS_PENDING_REVIEW)) {
      adminRealtimeService.notifyPendingReviewCreated();
    }
  }

  private void ensureContentShape(Article article) {
    if (!StringUtils.hasText(article.getContentType())) {
      if ("video".equalsIgnoreCase(article.getMediaType())) {
        article.setContentType("video");
      } else {
        article.setContentType("article");
      }
    }

    if (!StringUtils.hasText(article.getPublishStatus())) {
      article.setPublishStatus(resolvePublishStatusLabel(article.getIsDraft()));
    }

    if (!StringUtils.hasText(article.getVisibility())) {
      article.setVisibility("public");
    }

    if (!StringUtils.hasText(article.getMediaUrl()) && StringUtils.hasText(article.getVideoUrl())) {
      article.setMediaUrl(article.getVideoUrl());
    }

    if (!StringUtils.hasText(article.getCoverUrl()) && StringUtils.hasText(article.getCover())) {
      article.setCoverUrl(article.getCover());
    }

    if (!StringUtils.hasText(article.getExcerpt())) {
      article.setExcerpt(resolveExcerpt(article.getSummaryAi(), article.getContent()));
    }
  }

  // 确保目标文章存在且归当前用户所有。
  private Article requireOwnedArticle(Long articleId, Long userId) {
    Article existed = articleService.getById(articleId);
    if (existed == null || isDeleted(existed.getIsDeleted())) {
      return null;
    }
    if (!Objects.equals(existed.getUserId(), userId)) {
      return null;
    }
    return existed;
  }

  // 发布/保存文章入口：计算状态、保存正文，并同步文章与标签的关联关系。
    @Operation(summary = "文章接口")
  @PreAuthorize("isAuthenticated()")
  @PostMapping
  // 创建新文章，并处理标签、摘要和审核状态等附加逻辑。
  public Map<String, Object> create(@org.springframework.web.bind.annotation.RequestBody ArticleCreateRequest req) {
    Article a = new Article();
    Authentication auth = SecurityContextHolder.getContext().getAuthentication();
    Long userId = resolveCurrentUserId(auth);
    ensureUserCanWrite(userId);
    a.setUserId(userId);
    if (!StringUtils.hasText(req.getTitle())) {
      throw new IllegalArgumentException("Title cannot be empty");
    }
    if (!StringUtils.hasText(req.getContent())) {
      throw new IllegalArgumentException("Content cannot be empty");
    }
    a.setTitle(req.getTitle());
    a.setContent(req.getContent());
    a.setCover(req.getCover());
    a.setMediaType(req.getMediaType());
    a.setImagesJson(req.getImagesJson());
    a.setVideoUrl(req.getVideoUrl());
    a.setContentType(resolveContentType(req));
    a.setVisibility(resolveVisibility(req));
    a.setMediaUrl(resolveMediaUrl(req));
    a.setCoverUrl(resolveCoverUrl(req));
    a.setExcerpt(resolveExcerpt(req.getExcerpt(), a.getContent()));
    a.setViewCount(0);
    a.setLikeCount(0);
    a.setCollectCount(0);
    a.setShareCount(0);
    // AI闂傚倸鍊搁崐鐑芥嚄閸洏鈧焦绻濋崘鈺佸伎闂侀潧鐗嗛ˇ顐﹀焵椤掑﹦鐣电€规洖銈告俊鐑芥晲閸屾矮澹曢梺鍛婄☉閻°劑寮插┑瀣厱閻忕偛澧介埊鏇熺箾閸涱喚澧垫慨濠冩そ瀹曟粓骞撻幒宥囧嚬缂傚倷娴囬褔宕愰懡銈呭灊闁挎繂鎲橀弮鍫濈劦妞ゆ帒瀚粻鎺楁⒒娴ｇ懓顕滅紒璇插€块獮濠囧箛閺夎法鍘洪悗鍏夊亾闁逞屽墰濡叉劙骞掗幘瀵哥Ф闂佸疇妗ㄧ欢锟犲汲椤撶姷纾藉ù锝囶焾閳ь剙婀遍弫顔嘉旈崨顓犵暰闂佸搫鍟悧鍡涳綖閸涘瓨鐓冮弶鐐村椤︼箓鎽跺鑸碘拻闁稿本鐟чˇ锕傛煙绾板崬浜扮€规洘鍔楃划娆徫涢崹顐ｃ仢闁轰礁鍟村畷鎺戭潩椤撶啘姘舵⒒娴ｅ憡鍟炵紒瀣笒椤洤鈻庨幘鏉戝壒濠德板€曢幊蹇涙偂濞戞埃鍋撶憴鍕儎闁哥姵鐗犲畷鏉款潩鐠哄搫鍤戦梺?00闂傚倸鍊峰ù鍥敋瑜忛埀顒佺▓閺呮繄鍒掑▎鎾崇婵＄偛鐨烽崑鎾诲礃椤旇偐鐤€濡炪倖姊婚悺鏂款焽閻斿吋鈷掑〒姘搐婢ь喚绱掓径濠庡殶闁瑰弶鎸抽弫鍐磼濮橀硸鍟囬梺鍝勵槸閻楀棙鏅舵禒瀣畺濠靛倸鎲￠悡娑樸€掑锝呬壕缂備胶濮甸悧鐘差嚕鐠囨祴妲堟俊顖炴敱閻庤鈹戦埥鍡楃仴婵炲拑绲剧粋鎺楊敇閻愨晜鏂€闂佺粯鍔樼亸娆撳箺閻樼粯鐓熼柍鍝勶工閻忥箓鏌ｅ☉鍗炴珝妤犵偛顑夐弫鍌炴嚃閳哄啠妫ㄥ┑锛勫亼閸婃牠骞栭銈嗩潟闁哄洠鎳為崶銊ヮ嚤閻庢稒菤閹峰搫鈹戦悙璺鸿敿妞ゆ柨锕﹂懞杈ㄧ鐎ｎ偆鍘遍梺缁樕戦悡锟犲矗閸曨垱鐓欐い鏂垮悑閸嬨儳鈧娲橀悷鈺傛叏閸ヮ灔搴ㄥ閵堝棌鎷绘繛杈剧到濠€鍗烇耿娴犲鐓曢柕濞垮労閻撹偐鈧娲戦崡鎶界嵁閸ヮ剙绾ч柛顭戝枤閳ь剦鍘奸埞鎴︻敊缁涘鍔搁梺绯曟櫆閻楃姴顕?
    a.setSummaryAi(resolveSummaryAi(req.getSummaryAi(), a.getContent()));
    a.setIsDraft(resolveSubmitStatus(req, a));
    a.setPublishStatus(resolvePublishStatusLabel(a.getIsDraft()));
    articleService.save(a);
    notifyAdminReviewQueueIfNeeded(null, a.getIsDraft());
    java.util.Set<Long> tagIdSet = mergeTagIdsAndNames(req, a.getTitle(), a.getContent());
    for (Long tagId : tagIdSet) {
      com.smartlearing.smartlearning.modules.tag.entity.ArticleTag at = new com.smartlearing.smartlearning.modules.tag.entity.ArticleTag();
      at.setArticleId(a.getId());
      at.setTagId(tagId);
      try {
        articleTagMapper.insert(at);
      } catch (Exception ignored) {
      }
    }
    Map<String, Object> resp = new HashMap<>();
    resp.put("id", a.getId());
    resp.put("isDraft", a.getIsDraft());
    resp.put("contentType", a.getContentType());
    resp.put("publishStatus", a.getPublishStatus());
    resp.put("visibility", a.getVisibility());
    resp.put("mediaUrl", a.getMediaUrl());
    resp.put("coverUrl", a.getCoverUrl());
    resp.put("excerpt", a.getExcerpt());
    return resp;
  }
  // AI 写作助手入口：前端传标题、正文和操作类型，具体模型调用交给服务层统一处理。
    @Operation(summary = "文章接口")
  @PreAuthorize("isAuthenticated()")
  @PostMapping("/assistant")
  // 调用文章 AI 助手，为标题、续写、润色等场景生成结果。
  public Map<String, Object> assistant(@org.springframework.web.bind.annotation.RequestBody Map<String, Object> body) {
    String title = asString(body == null ? null : body.get("title"));
    String content = asString(body == null ? null : body.get("content"));
    String action = asString(body == null ? null : body.get("action"));
    return articleAssistantService.runAssistant(title, content, action);
  }

  // 从松散的 Map 请求体里安全取字符串。
  // 把通用请求字段安全转换为字符串。
  private String asString(Object value) {
    return value == null ? "" : String.valueOf(value).trim();
  }

  // 从松散的 Map 请求体里安全取整数。
  // 把通用请求字段安全转换为整数。
  private Integer asInteger(Object value) {
    if (value == null) {
      return null;
    }
    if (value instanceof Number number) {
      return number.intValue();
    }
    try {
      return Integer.parseInt(String.valueOf(value).trim());
    } catch (Exception ignored) {
      return null;
    }
  }

  // 决定最终保存的 AI 摘要内容，必要时从正文自动生成。
  private String resolveSummaryAi(String requestedSummary, String content) {
    String summary = sanitizeRequestedSummaryAi(requestedSummary);
    if (!StringUtils.hasText(summary)) {
      summary = buildSummaryFallbackFromContent(content);
    }
    if (!StringUtils.hasText(summary)) {
      return "";
    }
    return summary.length() <= 200 ? summary : summary.substring(0, 200);
  }

    @Operation(summary = "文章接口")
  @GetMapping("/{id}")
  // 获取单篇文章详情，并校验当前访问权限。
  public Article get(@PathVariable Long id) {
    Article article = articleService.getById(id);
    Authentication auth = SecurityContextHolder.getContext().getAuthentication();
    if (!canAccessArticle(article, auth)) {
      return null;
    }
    enrichArticleMeta(article);
    return article;
  }

    @Operation(summary = "文章接口")
  @GetMapping("/list")
  // 分页获取公开文章列表，支持搜索和状态过滤。
  public IPage<Article> list(@RequestParam(defaultValue = "1") long page,
      @RequestParam(defaultValue = "10") long size,
      @RequestParam(required = false) Integer draft,
      @RequestParam(required = false) Long userId,
      @RequestParam(required = false) String keyword) {
    com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<Article> qw = new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<>();
    qw.eq("is_deleted", 0);
    if (draft != null) {
      if (draft == ARTICLE_STATUS_PENDING_REVIEW) {
        qw.in("is_draft", List.of(ARTICLE_STATUS_PENDING_REVIEW, ARTICLE_STATUS_DRAFT));
      } else {
        qw.eq("is_draft", draft);
      }
    } else {
      qw.eq("is_draft", ARTICLE_STATUS_PUBLISHED);
    }
    if (userId != null) {
      qw.eq("user_id", userId);
    }
    // 濠电姷鏁告慨鐑藉极閹间礁纾块柟瀵稿Х缁€濠囨煃瑜滈崜姘跺Φ閸曨垰鍗抽柛鈩冾殔椤忣亪鏌涘▎蹇曠闁哄矉缍侀獮鍥敆娴ｇ懓鍓电紓鍌欒閸嬫捇鏌涘畝鈧崑鐐烘偂濞嗘挻鐓欐い鏍ㄧ⊕缁惰尙鎮鑸碘拺闁告繂瀚ˉ鐐烘煟閳哄﹤鐏︽鐐插暢閵囨劙骞掗幋鐘测偓鐐烘偡濠婂啰绠查柣妤€閰ｅ缁樻媴缁涘娈愰梺鍝ュУ閻楁粍绔熼弴銏╂晣闁绘劕绋勭紞渚€鐛崶鈺傛殰妞ゆ柨澧介埣銈嗕繆閻愵亜鈧牠寮婚妸锔芥珷濞寸姴顑嗛崑姗€鏌曟径鍡樻珕闁抽攱鍨垮濠氬醇濮橆厽鐝楃紓浣插亾閻庯綆鍠楅悡鏇㈡煛閸屾繃纭堕弫鍫ユ⒑鐠団€虫灁闁稿海鏁诲顐﹀箛閺夊灝鑰垮銈嗘尵婵兘鎮￠幋鐐电瘈缁剧増蓱椤﹪鏌涢妸褎鏆い銏′亢椤﹀綊鏌熼鐭亣鐏冮梺鍛婁緱閸犳岸宕㈤柆宥嗏拺鐟滅増甯掓禍浼存煕閹炬潙鍝虹€规洖纾幉鎾礋閳衡偓缁ㄥ姊洪崫鍕殜闁稿鎹囬弻娑㈠籍閳ь剟鎮у鍛灊婵炲棙鍔曠欢鐐烘煙閺夎法浠涢柡鍜冪秮濮婅櫣绱掑Ο鑽ゅ弳婵犻潧鍊瑰Λ鍐箠濡ゅ懎閱囬柡鍥╁仧椤﹂亶姊洪崫鍕犻柛鏂挎捣瀵囧焵椤掑嫭鈷戠紒瀣濠€鐗堟叏濡濮傜€规洖鎼鍏煎緞鐎Ｑ勫?
    if (keyword != null && !keyword.trim().isEmpty()) {
      qw.and(wrapper -> wrapper
          .like("title", keyword.trim())
          .or()
          .like("content", keyword.trim()));
    }
    qw.orderByDesc("create_time");
    IPage<Article> pageResult = articleService.page(new Page<>(page, size), qw);
    enrichArticleMeta(pageResult.getRecords());
    return pageResult;
  }

    @Operation(summary = "文章接口")
  @GetMapping("/user/{userId}/list")
  // 分页查询指定用户的公开文章。
  public IPage<Article> listByUser(@PathVariable Long userId,
      @RequestParam(defaultValue = "1") long page,
      @RequestParam(defaultValue = "10") long size) {
    com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<Article> qw = new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<>();
    qw.eq("user_id", userId)
        .eq("is_draft", ARTICLE_STATUS_PUBLISHED)
        .eq("is_deleted", 0)
        .orderByDesc("create_time");
    IPage<Article> pageResult = articleService.page(new Page<>(page, size), qw);
    enrichArticleMeta(pageResult.getRecords());
    return pageResult;
  }

    @Operation(summary = "文章接口")
  @PreAuthorize("isAuthenticated()")
  @GetMapping("/my")
  // 分页查询当前登录用户自己的文章，包含审核状态。
  public IPage<Article> getMyArticles(Authentication auth,
      @RequestParam(defaultValue = "1") long page,
      @RequestParam(defaultValue = "10") long size,
      @RequestParam(required = false) String status) {
    Long userId = Long.parseLong(auth.getName());
    com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<Article> qw = new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<>();
    qw.eq("user_id", userId);

    // 闂傚倸鍊搁崐椋庣矆娓氣偓楠炴牠顢曢妶鍥╃厠闂佺粯鍨堕弸鑽ょ礊閺嵮岀唵閻犺櫣灏ㄩ崝鐔兼煛閸℃劕鈧洟濡撮幒鎴僵闁挎繂鎳嶆竟鏇㈡⒒娴ｇ瓔鍤冮柛鐘冲浮瀵煡鎮╃拠鑼枃濠电姴锕ら幊搴ㄥ几閸喍绻嗘い鏍ㄧ箖閵嗗啫顭跨憴鍕缂佺粯绋掑蹇涘礈瑜忚ⅲ婵犵數鍋涢幏鎴犵礊娓氣偓閻涱喖螖閸涱喗娅滄繝銏ｆ硾椤戝倿骞?
    if ("draft".equals(status)) {
      qw.in("is_draft", List.of(ARTICLE_STATUS_PENDING_REVIEW, ARTICLE_STATUS_DRAFT));
    } else if ("published".equals(status)) {
      qw.eq("is_draft", ARTICLE_STATUS_PUBLISHED);
    }
    // 婵犵數濮烽弫鍛婃叏閻戝鈧倹绂掔€ｎ亞鍔﹀銈嗗坊閸嬫捇鏌涢悢閿嬪仴闁糕斁鍋撳銈嗗坊閸嬫挾绱撳鍜冭含妤犵偛鍟灒闁煎鍊楅悾鐣岀磽娓氬洤浜炴い鏇us婵犵數濮烽弫鎼佸磻閻愬搫鍨傞柛顐ｆ礀缁犳澘螖閿濆懎鏆為柛搴＄Ч閺岋綁寮介妸銉︽殢l闂?all"闂傚倸鍊搁崐鐑芥倿閿旈敮鍋撶粭娑樻噽閻瑩鏌熺€电浠ч梻鍕閺岋繝宕橀妸銉㈠亾閼姐倗涓嶉柡鍌涱儥閻斿棝鎮规潪鎷岊劅闁诲繑鐓￠獮鏍ㄦ綇閸撗吷戦柣搴㈢瀹€鎼佸蓟閻旇櫣纾兼俊顖濇〃閸掑﹤鈹戦悙璺轰汗婵犫偓閸х櫖draft闂傚倸鍊搁崐椋庣矆娓氣偓楠炴牠顢曚綅閸ヮ剦鏁冮柨鏇楀亾闁绘帒鐏氶妵鍕箳閸℃ぞ澹曢柣搴㈩問閸犳牠鎮ユ總鎼炩偓?

    qw.orderByDesc("create_time");
    IPage<Article> pageResult = articleService.page(new Page<>(page, size), qw);
    enrichArticleMeta(pageResult.getRecords());
    return pageResult;
  }
    @Operation(summary = "文章接口")
  @PreAuthorize("isAuthenticated()")
  @GetMapping("/my/collections")
  // 分页查询当前用户收藏的文章。
  public IPage<Article> getMyCollections(Authentication auth,
      @RequestParam(defaultValue = "1") long page,
      @RequestParam(defaultValue = "10") long size) {
    Long userId = Long.parseLong(auth.getName());

    // 闂傚倸鍊搁崐椋庣矆娓氣偓楠炴牠顢曢妶鍡椾粡濡炪倖鍔х粻鎴犲閸ф鐓欑紓浣靛灩濞呮﹢鏌℃担鍓插剱濞ｅ洤锕俊鍫曞川椤斿吋顏￠梻浣侯焾椤戝啴宕濋幋锕€钃熼柡鍥╁枔缁♀偓闂婎偄娲﹀ú婊堝汲閻樼粯鈷戠紓浣股戠亸鐗堢箾閼碱剙鏋涚€殿喖顭烽弫鎾绘偐閼碱剙濮︽俊鐐€栫敮鎺斺偓姘煎墰缁顫濋懜鐢靛幗濠德板€愰崑鎾绘煟濡や胶鐭婇摶鐐虹叓閸ャ劎鈯曢柍閿嬪灦閹便劑鎮烽悧鍫熸倷婵犵鈧偨鍋㈤柟顔筋殔椤繈鎮℃惔锛勭潉闁诲孩顔栭崰妤呭箖閸屾氨鏆︽慨妞诲亾妞ゃ垺妫冨畷鍗炍旈埀顒傛喆閿曞倹鈷掑ù锝堟鐢稒绻涢崣澶岀煉鐎规洘娲熼、姗€濮€閳锯偓閹锋椽姊洪崨濠勨槈闁挎洏鍊楃划顓烆潩椤撴粈绨婚梺闈涱焾閸庡搫螣閳ь剚绻?
    com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<com.smartlearing.smartlearning.modules.article.entity.ArticleCollect> collectQw = new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<>();
    collectQw.eq("user_id", userId).orderByDesc("id");

    java.util.List<com.smartlearing.smartlearning.modules.article.entity.ArticleCollect> collects = articleCollectMapper
        .selectList(collectQw);

    if (collects == null || collects.isEmpty()) {
      // 濠电姷鏁告慨鐑藉极閹间礁纾绘繛鎴炵懃缁剁偤鏌涢妷顔煎缂佲偓閸喓绡€闂傚牊绋掗敍鏃堟煠閺夎法浠㈤柕鍡樺笒椤繈鏁愰崨顒€顥氶梺璇插椤旀牠宕伴幘璇茬闁硅揪濡囧畵渚€鏌涢埄鍐姇闁稿顑夐弻娑㈩敃椤愵澀绨煎銈冨劜濡啫顫忕紒妯诲闁告稑锕ラ崕鎾绘⒑缁嬪尅鍔熸い顓炵墢閸欏懘姊洪棃娴ュ牓寮插鍫濈；闁绘柨鍚嬮悡鐔兼煙鏉堝墽鍒扮悮姘舵⒑閸濆嫭濯奸柛鎾寸洴閸┾偓妞ゆ巻鍋撻柛妯荤矒瀹曟垿骞樼紒妯煎幈闂佽婢橀崥鈧紒銊ㄥГ閵囧嫰寮▎鐐枅濠殿喖锕ュ浠嬬嵁閺嶎厽鍊烽柟缁樺笒琚橀梻鍌欒兌椤牓顢栭崶顒€绐楅柡宥庡幖閺勩儵鏌ｉ幇顒佹儓闁告劏鍋撻梻渚€娼ч…顓犲緤閼测晞濮冲┑鐘崇閳锋垶鎱ㄩ悷鐗堟悙闁诲繆鏅犻弻鐔访圭€Ｑ冧壕闁归鐒︾粋?
      return new Page<>(page, size);
    }

    // 闂傚倸鍊搁崐椋庣矆娴ｉ潻鑰块弶鍫氭櫅閸ㄦ繃銇勯弽顐粶缂佲偓婢舵劖鐓涢柛銈呯埣椤ｏ箑效濡ゅ懏鈷戦柟鑲╁仜閸旀挳鏌涢幘瀵告噧閾荤偞鎱ㄥ璇蹭壕闂佸搫鏈惄顖涗繆閻戣棄顫呴柍鈺佸暟瑜板洭鏌ｉ悢鍝ョ煁濠㈢懓妫涚划鈺冪玻椤忓牊鈷掗柛灞剧懅椤︼箓鏌熺拠褏纾块柡渚囧枛铻栭柛娑卞亐閸嬫捇宕橀埡浣虹獮闂佸綊鍋婇崕?
    java.util.List<Long> articleIds = collects.stream()
        .map(com.smartlearing.smartlearning.modules.article.entity.ArticleCollect::getArticleId)
        .collect(java.util.stream.Collectors.toList());

    // 闂傚倸鍊搁崐椋庣矆娓氣偓楠炴牠顢曢妶鍥╃厠闂佺粯鍨堕弸鑽ょ礊閺嵮岀唵閻犺櫣灏ㄩ崝鐔兼煛閸℃劕鈧洟濡撮幒鎴僵闁挎繂鎳嶆竟鏇㈡煟鎼淬埄鍟忛柛锝庡櫍瀹曟粓鎮㈡搴㈡闂佸壊鍋呭ú鏍偂濞戙垺鐓曢柟鎵虫櫅婵″ジ鏌嶇拠鑼崥D闂傚倸鍊搁崐椋庣矆娓氣偓楠炴牠顢曢妶鍡椾粡濡炪倖鍔х粻鎴犲閸ф鐓欑紓浣靛灩濞呮﹢鏌℃担鍓插剱濞ｅ洤锕俊鍫曞川椤斿吋顏犳繝纰樻閸嬪懘鏁冮姀銈呰摕婵炴垯鍨瑰敮闂侀潧绻嗛崜婵嬫偟閺嶎厽鍋℃繝濠傚缁跺弶绻涚涵椋庣瘈妤犵偛鍟抽妵鎰板箳閹寸姴鈧偤姊虹紒妯虹伇濠殿喓鍊濋、鎾愁吋婢跺鎷?
    com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<Article> articleQw = new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<>();
    articleQw.in("id", articleIds).orderByDesc("create_time");

    IPage<Article> pageResult = articleService.page(new Page<>(page, size), articleQw);
    enrichArticleMeta(pageResult.getRecords());
    return pageResult;
  }
    @Operation(summary = "文章接口")
  @GetMapping("/user/{userId}")
  // 获取指定用户的全部公开文章列表，常用于轻量概览场景。
  public java.util.List<Article> listByUserAll(@PathVariable Long userId,
      @RequestParam(required = false, defaultValue = "20") Integer limit) {
    com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<Article> qw = new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<>();
    qw.eq("user_id", userId)
        .eq("is_draft", ARTICLE_STATUS_PUBLISHED)
        .eq("is_deleted", 0)
        .orderByDesc("create_time");
    com.baomidou.mybatisplus.extension.plugins.pagination.Page<Article> p = new com.baomidou.mybatisplus.extension.plugins.pagination.Page<>(
        1, limit == null || limit <= 0 ? 20 : limit);
    return articleService.page(p, qw).getRecords();
  }

    @Operation(summary = "文章接口")
  @GetMapping("/user/{userId}/count")
  // 统计指定用户的文章数量。
  public long countByUser(@PathVariable Long userId) {
    com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<Article> qw = new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<>();
    qw.eq("user_id", userId).eq("is_draft", 0).eq("is_deleted", 0);
    long count = articleService.count(qw);

    // 闂傚倸鍊峰ù鍥х暦閸偅鍙忛柟缁㈠櫘閺佸嫰鏌涘☉娆愮稇闁汇値鍣ｉ弻鐔煎箚閺夊晝鎾绘煕鎼粹槄鏀婚柕鍥у瀵粙顢曢～顓犳崟缂傚倷绶￠崑鍕矓瑜版帒钃熼柡鍥╁枎缁剁偤鏌涢锝囩畵濠殿喓鍨荤槐?
    System.out.println("ArticleController.countByUser - userId: " + userId + ", count: " + count);

    return count;
  }

    @Operation(summary = "文章接口")
  @PreAuthorize("isAuthenticated()")
  @PutMapping("/{id}")
  // 更新当前用户拥有的文章内容与标签。
  public boolean update(@PathVariable Long id,
      @org.springframework.web.bind.annotation.RequestBody ArticleCreateRequest req) {
    Authentication auth = SecurityContextHolder.getContext().getAuthentication();
    Long userId = resolveCurrentUserId(auth);
    ensureUserCanWrite(userId);
    Article existed = requireOwnedArticle(id, userId);
    if (existed == null) {
      return false;
    }
    if (!StringUtils.hasText(req.getTitle())) {
      throw new IllegalArgumentException("Title cannot be empty");
    }
    if (!StringUtils.hasText(req.getContent())) {
      throw new IllegalArgumentException("Content cannot be empty");
    }
    Article a = new Article();
    a.setId(id);
    a.setTitle(req.getTitle());
    a.setContent(req.getContent());
    a.setCover(req.getCover());
    a.setMediaType(req.getMediaType());
    a.setImagesJson(req.getImagesJson());
    a.setVideoUrl(req.getVideoUrl());
    a.setSummaryAi(resolveSummaryAi(req.getSummaryAi(), req.getContent()));
    a.setContentType(resolveContentType(req));
    a.setVisibility(resolveVisibility(req));
    a.setMediaUrl(resolveMediaUrl(req));
    a.setCoverUrl(resolveCoverUrl(req));
    a.setExcerpt(resolveExcerpt(req.getExcerpt(), req.getContent()));
    a.setIsDraft(resolveSubmitStatus(req, a));
    a.setPublishStatus(resolvePublishStatusLabel(a.getIsDraft()));
    boolean ok = articleService.updateById(a);
    if (ok) {
      notifyAdminReviewQueueIfNeeded(existed.getIsDraft(), a.getIsDraft());
      // ????????????????????????????????????????????????????????????????
      com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<com.smartlearing.smartlearning.modules.tag.entity.ArticleTag> delQw = new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<>();
      delQw.eq("article_id", id);
      articleTagMapper.delete(delQw);
      java.util.Set<Long> tagIdSet = mergeTagIdsAndNames(req, a.getTitle(), a.getContent());
      for (Long tagId : tagIdSet) {
        com.smartlearing.smartlearning.modules.tag.entity.ArticleTag at = new com.smartlearing.smartlearning.modules.tag.entity.ArticleTag();
        at.setArticleId(id);
        at.setTagId(tagId);
        try {
          articleTagMapper.insert(at);
        } catch (Exception ignored) {
        }
      }
    }
    return ok;
  }

    @Operation(summary = "文章接口")
  @PreAuthorize("isAuthenticated()")
  @PatchMapping("/{id}/summary-ai")
  // 仅更新文章的 AI 摘要字段，避免覆盖其他正文内容。
  public boolean updateSummaryAi(@PathVariable Long id,
      @org.springframework.web.bind.annotation.RequestBody Map<String, Object> body) {
    Authentication auth = SecurityContextHolder.getContext().getAuthentication();
    Long userId = resolveCurrentUserId(auth);
    ensureUserCanWrite(userId);

    Article existed = requireOwnedArticle(id, userId);
    if (existed == null) {
      return false;
    }

    String requestedSummary = asString(body == null ? null : body.get("summaryAi"));
    String summary = resolveSummaryAi(requestedSummary, existed.getContent());

    Article patch = new Article();
    patch.setId(id);
    patch.setSummaryAi(summary);
    return articleService.updateById(patch);
  }

  // 从标题和正文中提取话题标签。
  private java.util.Set<String> extractHashtags(String title, String content) {
    java.util.Set<String> set = new java.util.HashSet<>();
    String src = (title == null ? "" : title) + "\n" + (content == null ? "" : content);
    java.util.regex.Pattern p = java.util.regex.Pattern.compile("#([A-Za-z0-9_一-龥]{1,30})");
    java.util.regex.Matcher m = p.matcher(src);
    while (m.find()) {
      String name = m.group(1);
      if (name != null && !name.isBlank()) {
        set.add(name);
      }
    }
    return set;
  }

    @Operation(summary = "文章接口")
  @PreAuthorize("isAuthenticated()")
  @DeleteMapping("/{id}")
  // 删除当前用户拥有的文章。
  public boolean delete(@PathVariable Long id) {
    Authentication auth = SecurityContextHolder.getContext().getAuthentication();
    Long userId = resolveCurrentUserId(auth);
    ensureUserCanWrite(userId);
    Article existed = requireOwnedArticle(id, userId);
    if (existed == null) {
      return false;
    }
    return articleService.removeById(id);
  }

    @Operation(summary = "文章接口")
  @PreAuthorize("isAuthenticated()")
  @PostMapping("/{id}/publish")
  // 将草稿或待发布文章提交为正式发布状态。
  public boolean publish(@PathVariable Long id) {
    Authentication auth = SecurityContextHolder.getContext().getAuthentication();
    Long userId = resolveCurrentUserId(auth);
    ensureUserCanWrite(userId);
    Article existed = requireOwnedArticle(id, userId);
    if (existed == null) {
      return false;
    }
    ensureContentShape(existed);
    Article a = new Article();
    a.setId(id);
    a.setIsDraft(resolvePublishStatus(existed));
    a.setPublishStatus(resolvePublishStatusLabel(a.getIsDraft()));
    return articleService.updateById(a);
  }

    @Operation(summary = "文章接口")
  @PreAuthorize("isAuthenticated()")
  @PostMapping("/{id}/unpublish")
  // 取消文章发布状态，使其回到非公开状态。
  public boolean unpublish(@PathVariable Long id) {
    Authentication auth = SecurityContextHolder.getContext().getAuthentication();
    Long userId = resolveCurrentUserId(auth);
    ensureUserCanWrite(userId);
    Article existed = requireOwnedArticle(id, userId);
    if (existed == null) {
      return false;
    }
    Article a = new Article();
    a.setId(id);
    a.setIsDraft(ARTICLE_STATUS_DRAFT);
    a.setPublishStatus(resolvePublishStatusLabel(a.getIsDraft()));
    return articleService.updateById(a);
  }
    @Operation(summary = "文章接口")
  @PreAuthorize("isAuthenticated()")
  @PostMapping("/{id}/like")
  // 对文章执行点赞切换，并返回最新互动状态。
  public Map<String, Object> toggleLike(@PathVariable Long id) {
    Authentication auth = SecurityContextHolder.getContext().getAuthentication();
    Long userId = 0L;
    if (auth != null && auth.getPrincipal() != null) {
      try {
        userId = Long.parseLong(String.valueOf(auth.getPrincipal()));
      } catch (NumberFormatException ignored) {
      }
    }

    ensureUserCanWrite(userId);

    Map<String, Object> result = new HashMap<>();

    if (userId == null || userId <= 0) {
      result.put("isLiked", false);
      result.put("likeCount", 0);
      return result;
    }

    // 濠电姷鏁告慨鐑姐€傞挊澹╋綁宕ㄩ弶鎴狅紱闂侀€炲苯澧撮柡灞剧〒閳ь剨缍嗛崑鍛暦瀹€鍕厸鐎光偓鐎ｎ剛锛熸繛瀵稿婵″洭骞忛悩璇茬闁圭儤鍩堝銉モ攽閻樻鏆柍褜鍓欓崯璺ㄧ棯瑜旈弻鐔碱敊閻撳簶鍋撻幖浣瑰仼闁绘垼妫勫敮闂佸啿鎼崐鐟扳枍閸ヮ剚鈷戦梺顐ゅ仜閼活垱鏅剁€电硶鍋撶憴鍕闁荤啿鏅犲顐㈩吋婢跺﹦顦板銈嗘尵婵妲愰弻銉︹拻濠电姴楠告禍婊勭箾鐠囇呯暠閻撱倝鏌″鍐ㄥ妞も晠鏀遍妵鍕冀椤愵澀娌梺?
    com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<com.smartlearing.smartlearning.modules.article.entity.ArticleLike> qw = new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<>();
    qw.eq("article_id", id).eq("user_id", userId);
    com.smartlearing.smartlearning.modules.article.entity.ArticleLike existed = articleLikeMapper.selectOne(qw);

    Article a = articleService.getById(id);
    if (a == null) {
      result.put("isLiked", false);
      result.put("likeCount", 0);
      return result;
    }

    boolean isLiked;
    if (existed == null) {
      // 濠电姷鏁告慨鐑藉极閹间礁纾块柟瀵稿Х缁€濠囨煃瑜滈崜姘跺Φ閸曨垰鍗抽柛鈩冾殔椤忣亪鏌涘▎蹇曠闁哄矉缍侀獮鍥敊閻撳骸顬嗛梻浣侯焾閿曨亪藟閹剧粯鍎夋い蹇撶墱閺佸洭鏌ｉ幇顓熺稇婵炲憞鍐炬富?
      com.smartlearing.smartlearning.modules.article.entity.ArticleLike x = new com.smartlearing.smartlearning.modules.article.entity.ArticleLike();
      x.setArticleId(id);
      x.setUserId(userId);
      try {
        articleLikeMapper.insert(x);
        if (a.getUserId() != null) {
          notificationService.notifyArticleLike(userId, a.getUserId(), id);
        }
        isLiked = true;
        // 婵犵數濮烽弫鍛婃叏椤撱垹绠柛鎰靛枛瀹告繃銇勯幘瀵哥畺妞ゎ偅娲熷缁樼瑹閳ь剙顭囬懡銈呯筏闁诡垎灞惧瘜闂佽姤锚椤︿粙宕甸弴銏″€甸柣銏㈡暩閵嗗﹪鏌涚€ｎ偅灏柍钘夘槸閳诲秹鎼归銏紝闂佽鍣换婵嬪春閳ь剚銇勯幒鎴濐仾闁绘挾鍠栭弻锝呂熺捄銊х勘濡炪倖鏌ㄩˇ鐢稿蓟濞戙垹绠婚悗闈涙憸閻ゅ嫰鎮?
        a.setLikeCount((a.getLikeCount() == null ? 0 : a.getLikeCount()) + 1);
        articleService.updateById(a);
        // 婵犵數濮烽弫鎼佸磻閻樿绠垫い蹇撴缁躲倝鏌涢幘妤€鍟悘濠囨椤愩垺澶勭紒瀣灴閹偤宕归鐘辩盎闂佺懓鎼Λ妤佺妤ｅ啯鈷戠痪顓炴噺閻濐亪鏌熼悷鐗堝枠闁诡喕鍗抽、娆戞崉閵娧勬緫闂備礁鎼ú銊╁窗鎼淬劍鍎嶆い鎰堕檮閳锋垹绱撴担濮戭亝鎱ㄩ崶顒佺厽閹烘娊宕濋幋婵愬殨闁瑰墎鐡旈弫鍌炴煕椤愩倕鏋旈柛娆忓暙閳规垿鍩ラ崱妤冧淮濠电偛鎷戠徊璺ㄥ垝婵犳碍鍊绘俊顖炴櫜缁ㄥ姊虹憴鍕姢闁宦板姂瀹曟劙骞囬鐟颁壕婵炲牆鐏濆▍姗€鏌涚€ｎ亝顥㈢€殿噮鍋婇、姘跺焵椤掑嫨鈧礁鈻庨幘宕囶槶閻熸粌绻愰悾?1闂傚倸鍊搁崐鐑芥倿閿旈敮鍋撶粭娑樻噽閻瑩鏌熸潏楣冩闁稿顑夐悡顐﹀炊閵娧€妲堢紒鐐劤椤兘寮婚妸銉㈡斀闁糕剝锚椤︹晠鏌ｈ箛鎾剁闂佸府缍佸濠氭晲婢跺﹦顓哄┑鐘绘涧濞层倗绮ｅ☉姘辩＝濞达絾褰冩禍?
        var author = userMapper.selectById(a.getUserId());
        if (author != null) {
          author.setLikedCollectCount((author.getLikedCollectCount() == null ? 0 : author.getLikedCollectCount()) + 1);
          userMapper.updateById(author);
        }
      } catch (Exception e) {
        isLiked = false;
      }
    } else {
      // 闂傚倸鍊搁崐椋庣矆娓氣偓楠炲鏁撻悩鍐蹭画闂佹寧娲栭崐褰掑磻鐎ｎ偂绻嗛柕鍫濇噹閺嗙喖鏌ｉ鐔稿磳闁哄矉缍侀獮瀣晲閸涘懏鎹囬弻娑欑節閸ヨ埖顥栭梺姹囧労娴滎亪銆佸鈧幃娆撳级閹寸儐浠卞┑?
      int del = articleLikeMapper.delete(qw);
      if (del > 0) {
        isLiked = false;
        a.setLikeCount(Math.max(0, (a.getLikeCount() == null ? 0 : a.getLikeCount()) - 1));
        articleService.updateById(a);
        var author = userMapper.selectById(a.getUserId());
        if (author != null) {
          author.setLikedCollectCount(
              Math.max(0, (author.getLikedCollectCount() == null ? 0 : author.getLikedCollectCount()) - 1));
          userMapper.updateById(author);
        }
      } else {
        isLiked = true;
      }
    }
    // 闂傚倸鍊搁崐鎼佸磹閻戣姤鍊块柨鏇氶檷娴滃綊鏌涢幇鍏哥敖闁活厽鎹囬弻锝夊閵忊晝鍔搁梺钘夊暟閸犲酣鍩為幋锔藉亹闁告瑥顦ˇ鈺呮⒑閹肩偛鈧牕顫忔繝姘劦妞ゆ帒鍊归崵鈧柣搴㈠嚬閸樺ジ鈥﹂崹顔ョ喖鎮℃惔锝囩摌闂備胶顫嬮崟鍨暦闂佺粯鎸婚惄顖炲蓟濞戙埄鏁冮柨婵嗙墕椤ユ繃绻涚€涙鐭掔紒鐘崇墪椤繐煤椤忓嫪绱堕梺鍛婃处閸嬧偓闁稿鎸鹃幉鎾礋椤撶姴楠勯梻浣虹《閸撴繈濡靛☉銏犲嚑闁哄啫鐗婇悡娆撳级閸繂鈷旈柣锝堥哺娣囧﹪顢曢敐蹇氣偓鍧楁煛鐏炲墽娲村┑锛勫厴婵偓闁斥晛鍟拌ぐ鍥煟閻斿摜鐭嬫繝銏★耿閹ê鈹戞繝鍌滃€掗梻鍌欑劍閹爼宕曢懡銈呯筏闁兼亽鍎插▍鐘绘煙缂佹ê纭€?
    a = articleService.getById(id);
    result.put("isLiked", isLiked);
    result.put("likeCount", a != null ? (a.getLikeCount() == null ? 0 : a.getLikeCount()) : 0);

    return result;
  }
    @Operation(summary = "文章接口")
  @PreAuthorize("isAuthenticated()")
  @DeleteMapping("/{id}/like")
  // 显式取消对文章的点赞。
  public boolean unlike(@PathVariable Long id) {
    Authentication auth = SecurityContextHolder.getContext().getAuthentication();
    Long userId = 0L;
    if (auth != null && auth.getPrincipal() != null) {
      try {
        userId = Long.parseLong(String.valueOf(auth.getPrincipal()));
      } catch (NumberFormatException ignored) {
      }
    }
    if (userId == null || userId <= 0) {
      return false;
    }
    com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<com.smartlearing.smartlearning.modules.article.entity.ArticleLike> qw = new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<>();
    qw.eq("article_id", id).eq("user_id", userId);
    int del = articleLikeMapper.delete(qw);
    if (del > 0) {
      Article a = articleService.getById(id);
      if (a != null) {
        a.setLikeCount(Math.max(0, (a.getLikeCount() == null ? 0 : a.getLikeCount()) - 1));
        articleService.updateById(a);
        var author = userMapper.selectById(a.getUserId());
        if (author != null) {
          author.setLikedCollectCount(
              Math.max(0, (author.getLikedCollectCount() == null ? 0 : author.getLikedCollectCount()) - 1));
          userMapper.updateById(author);
        }
      }
    }
    return true;
  }
    @Operation(summary = "文章接口")
  @PreAuthorize("isAuthenticated()")
  @PostMapping("/{id}/collect")
  // 对文章执行收藏切换，并返回最新收藏状态。
  public Map<String, Object> toggleCollect(@PathVariable Long id) {
    Authentication auth = SecurityContextHolder.getContext().getAuthentication();
    Long userId = 0L;
    if (auth != null && auth.getPrincipal() != null) {
      try {
        userId = Long.parseLong(String.valueOf(auth.getPrincipal()));
      } catch (NumberFormatException ignored) {
      }
    }

    ensureUserCanWrite(userId);

    Map<String, Object> result = new HashMap<>();

    if (userId == null || userId <= 0) {
      result.put("isCollected", false);
      result.put("collectCount", 0);
      return result;
    }

    // 濠电姷鏁告慨鐑姐€傞挊澹╋綁宕ㄩ弶鎴狅紱闂侀€炲苯澧撮柡灞剧〒閳ь剨缍嗛崑鍛暦瀹€鍕厸鐎光偓鐎ｎ剛锛熸繛瀵稿婵″洭骞忛悩璇茬闁圭儤鍩堝銉モ攽閻樻鏆柍褜鍓欓崯璺ㄧ棯瑜旈弻鐔碱敊閻撳簶鍋撻幖浣瑰仼闁绘垼妫勫敮闂佸啿鎼崐鐟扳枍閸ヮ剚鈷戦梺顐ゅ仜閼活垱鏅剁€电硶鍋撶憴鍕闁荤啿鏅犲顐㈩吋婢跺﹦顦板銈嗘尵婵妲愰弻銉︹拻濠电姴楠告禍婊勭箾鐠囇呯暠妞ゎ偄绻楅妵鎰板箳閹寸偠绶㈡俊鐐€曠换鎰版偋婵犲洦鍋?
    com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<com.smartlearing.smartlearning.modules.article.entity.ArticleCollect> qw = new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<>();
    qw.eq("article_id", id).eq("user_id", userId);
    com.smartlearing.smartlearning.modules.article.entity.ArticleCollect existed = articleCollectMapper.selectOne(qw);

    Article a = articleService.getById(id);
    if (a == null) {
      result.put("isCollected", false);
      result.put("collectCount", 0);
      return result;
    }

    boolean isCollected;
    if (existed == null) {
      // 濠电姷鏁告慨鐑藉极閹间礁纾块柟瀵稿Х缁€濠囨煃瑜滈崜姘跺Φ閸曨垰鍗抽柛鈩冾殔椤忣亪鏌涘▎蹇曠闁哄矉缍侀獮鍥敆娴ｇ懓鍓电紓鍌氬€风拋鏌ュ疾閻樿钃熼柣鏃傗拡閺佸秵绻濇繝鍌氭灓闁哄棭鍘奸—?
      com.smartlearing.smartlearning.modules.article.entity.ArticleCollect x = new com.smartlearing.smartlearning.modules.article.entity.ArticleCollect();
      x.setArticleId(id);
      x.setUserId(userId);
      try {
        articleCollectMapper.insert(x);
        if (a.getUserId() != null) {
          notificationService.notifyArticleCollect(userId, a.getUserId(), id);
        }
        isCollected = true;
        // 婵犵數濮烽弫鍛婃叏椤撱垹绠柛鎰靛枛瀹告繃銇勯幘瀵哥畺妞ゎ偅娲熷缁樼瑹閳ь剙顭囬懡銈呯筏闁诡垎灞惧瘜闂佽姤锚椤︿粙宕甸弴銏″€甸柣銏㈡暩閵嗗﹪鏌涚€ｎ偅灏柍钘夘槸閳诲秹鎼归銏紝闂佽鍣换婵嬪春閳ь剚銇勯幒鎴濐仾闁绘挾鍠栭弻锝呂熺捄銊х勘濡炪倖鏌ㄩˇ鐢稿蓟濞戙垹绠婚悗闈涙憸閻ゅ嫰鎮?
        a.setCollectCount((a.getCollectCount() == null ? 0 : a.getCollectCount()) + 1);
        articleService.updateById(a);
        var author = userMapper.selectById(a.getUserId());
        if (author != null) {
          author.setLikedCollectCount((author.getLikedCollectCount() == null ? 0 : author.getLikedCollectCount()) + 1);
          userMapper.updateById(author);
        }
      } catch (Exception e) {
        isCollected = false;
      }
    } else {
      // 闂傚倸鍊搁崐椋庣矆娓氣偓楠炲鏁撻悩鍐蹭画闂佹寧娲栭崐褰掑磻鐎ｎ偂绻嗛柕鍫濇噹閺嗙喖鏌ｉ鐔稿磳闁哄矉缍侀獮瀣晲閸♀晜顥夌紓鍌氬€风拋鏌ュ疾閻樿钃熼柣鏃傗拡閺佸秵绻濇繝鍌氭灓闁哄棭鍘奸—?
      int del = articleCollectMapper.delete(qw);
      if (del > 0) {
        isCollected = false;
        a.setCollectCount(Math.max(0, (a.getCollectCount() == null ? 0 : a.getCollectCount()) - 1));
        articleService.updateById(a);
        var author = userMapper.selectById(a.getUserId());
        if (author != null) {
          author.setLikedCollectCount(
              Math.max(0, (author.getLikedCollectCount() == null ? 0 : author.getLikedCollectCount()) - 1));
          userMapper.updateById(author);
        }
      } else {
        isCollected = true;
      }
    }
    // 闂傚倸鍊搁崐鎼佸磹閻戣姤鍊块柨鏇氶檷娴滃綊鏌涢幇鍏哥敖闁活厽鎹囬弻锝夊閵忊晝鍔搁梺钘夊暟閸犲酣鍩為幋锔藉亹闁告瑥顦ˇ鈺呮⒑閹肩偛鈧牕顫忔繝姘劦妞ゆ帒鍊归崵鈧柣搴㈠嚬閸樺ジ鈥﹂崹顔ョ喖鎮℃惔锝囩摌闂備胶顫嬮崟鍨暦闂佺粯鎸婚惄顖炲蓟濞戙埄鏁冮柨婵嗙墕椤ユ繃绻涚€涙鐭掔紒鐘崇墪椤繐煤椤忓嫪绱堕梺鍛婃处閸嬧偓闁稿鎸鹃幉鎾礋椤撶姴楠勯梻浣虹《閸撴繈濡靛☉銏犲嚑闁哄啫鐗婇悡娆撳级閸繂鈷旈柣锝堥哺娣囧﹪顢曢敐蹇氣偓鍧楁煛鐏炲墽娲村┑锛勫厴婵偓闁斥晛鍟拌ぐ鍥煟閻斿摜鐭嬫繝銏★耿閹ê鈹戞繝鍌滃€掗梻鍌欑劍閹爼宕曢懡銈呯筏闁兼亽鍎插▍鐘绘煙缂佹ê纭€?
    a = articleService.getById(id);
    result.put("isCollected", isCollected);
    result.put("collectCount", a != null ? (a.getCollectCount() == null ? 0 : a.getCollectCount()) : 0);

    return result;
  }
    @Operation(summary = "文章接口")
  @PreAuthorize("isAuthenticated()")
  @DeleteMapping("/{id}/collect")
  // 显式取消文章收藏。
  public boolean uncollect(@PathVariable Long id) {
    Authentication auth = SecurityContextHolder.getContext().getAuthentication();
    Long userId = 0L;
    if (auth != null && auth.getPrincipal() != null) {
      try {
        userId = Long.parseLong(String.valueOf(auth.getPrincipal()));
      } catch (NumberFormatException ignored) {
      }
    }
    if (userId == null || userId <= 0) {
      return false;
    }
    com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<com.smartlearing.smartlearning.modules.article.entity.ArticleCollect> qw = new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<>();
    qw.eq("article_id", id).eq("user_id", userId);
    int del = articleCollectMapper.delete(qw);
    if (del > 0) {
      Article a = articleService.getById(id);
      if (a != null) {
        a.setCollectCount(Math.max(0, (a.getCollectCount() == null ? 0 : a.getCollectCount()) - 1));
        articleService.updateById(a);
        var author = userMapper.selectById(a.getUserId());
        if (author != null) {
          author.setLikedCollectCount(
              Math.max(0, (author.getLikedCollectCount() == null ? 0 : author.getLikedCollectCount()) - 1));
          userMapper.updateById(author);
        }
      }
    }
    return true;
  }
    @Operation(summary = "文章接口")
  @GetMapping("/{id}/status")
  // 查询单篇文章的互动状态，供前端初始化点赞和收藏按钮。
  public Map<String, Object> checkArticleStatus(@PathVariable Long id) {
    Authentication auth = SecurityContextHolder.getContext().getAuthentication();
    Long userId = 0L;
    if (auth != null && auth.getPrincipal() != null) {
      try {
        userId = Long.parseLong(String.valueOf(auth.getPrincipal()));
      } catch (NumberFormatException ignored) {
      }
    }

    Map<String, Object> result = new HashMap<>();
    result.put("isLiked", false);
    result.put("isCollected", false);

    if (userId != null && userId > 0) {
      // 濠电姷鏁告慨鐑姐€傞挊澹╋綁宕ㄩ弶鎴狅紱闂侀€炲苯澧撮柡灞剧〒閳ь剨缍嗛崑鍛暦瀹€鍕厸鐎光偓鐎ｎ剛锛熸繛瀵稿婵″洭骞忛悩璇茬闁圭儤鍩堝銉モ攽閻樻鏆柍褜鍓欓崯璺ㄧ棯瑜旈弻鐔碱敊閻撳簶鍋撻幖浣瑰仼闁绘垼妫勫敮闂佸啿鎼崐鐟扳枍閸ヮ剚鈷戦梺顐ゅ仜閼活垱鏅剁€电硶鍋撶憴鍕闁荤啿鏅犲顐﹀箻缂佹ê浜归梺鍛婂姈缁佹挳宕戦幘鎼Ч閹艰揪绲鹃敍蹇擃渻閵堝棙灏甸柛瀣仱瀹曟娊鎳為妷锝勭盎?
      com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<com.smartlearing.smartlearning.modules.article.entity.ArticleLike> likeQw = new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<>();
      likeQw.eq("article_id", id).eq("user_id", userId);
      long likeCount = articleLikeMapper.selectCount(likeQw);
      result.put("isLiked", likeCount > 0);

      // 濠电姷鏁告慨鐑姐€傞挊澹╋綁宕ㄩ弶鎴狅紱闂侀€炲苯澧撮柡灞剧〒閳ь剨缍嗛崑鍛暦瀹€鍕厸鐎光偓鐎ｎ剛锛熸繛瀵稿婵″洭骞忛悩璇茬闁圭儤鍩堝銉モ攽閻樻鏆柍褜鍓欓崯璺ㄧ棯瑜旈弻鐔碱敊閻撳簶鍋撻幖浣瑰仼闁绘垼妫勫敮闂佸啿鎼崐鐟扳枍閸ヮ剚鈷戦梺顐ゅ仜閼活垱鏅剁€电硶鍋撶憴鍕闁荤啿鏅犲顐﹀箻缂佹ê浜归梺鑲┾拡閸撴瑩骞楃€ｎ喗鈷掑ù锝囩摂閸ゅ啴鏌涢妸銊︾彧闁哄懓娉涜灃闁?
      com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<com.smartlearing.smartlearning.modules.article.entity.ArticleCollect> collectQw = new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<>();
      collectQw.eq("article_id", id).eq("user_id", userId);
      long collectCount = articleCollectMapper.selectCount(collectQw);
      result.put("isCollected", collectCount > 0);
    }

    return result;
  }
    @Operation(summary = "文章接口")
  @PostMapping("/batch-status")
  // 批量查询多篇文章的互动状态，减少前端逐条请求。
  public Map<String, Object> checkBatchArticleStatus(@RequestBody List<Long> articleIds) {
    Authentication auth = SecurityContextHolder.getContext().getAuthentication();
    Long userId = 0L;
    if (auth != null && auth.getPrincipal() != null) {
      try {
        userId = Long.parseLong(String.valueOf(auth.getPrincipal()));
      } catch (NumberFormatException ignored) {
      }
    }

    Map<String, Object> result = new HashMap<>();
    Map<Long, Boolean> likedMap = new HashMap<>();
    Map<Long, Boolean> collectedMap = new HashMap<>();

    if (userId != null && userId > 0 && articleIds != null && !articleIds.isEmpty()) {
      // 闂傚倸鍊搁崐椋庣矆娴ｈ櫣绀婂┑鐘插亞閻掔晫鎲歌箛鏇燁潟闁绘劕顕弧鈧梺鎼炲劀閸ヮ煉绱┑鐘垫暩閸嬫稑螣婵犲啰顩叉繝濠傜墛鐎氬懘鏌ｉ弬鍨倯闁绘挸绻愰…鍧楁嚋濞堣法鍔烽梺鍛娚戦惄顖炲蓟濞戙垹围闁告侗鍙庢导鍐⒑閸濆嫮鐒跨紓宥勭窔閻涱噣宕堕澶嬫櫔闂佸憡渚楅崰妤呭汲閻愮數纾介柛灞剧懅椤︼箓鏌涙繝鍌滅Ш鐎规洘绻傞埢搴ㄥ箻瀹曞洨鏆梻浣稿暱閹碱偊骞婅箛娑樺惞閻庯綆鍓涘Λ顖炴煟濡も偓閻擃偊顢旈崨顖ｆ锤?
      com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<com.smartlearing.smartlearning.modules.article.entity.ArticleLike> likeQw = new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<>();
      likeQw.in("article_id", articleIds).eq("user_id", userId);
      List<com.smartlearing.smartlearning.modules.article.entity.ArticleLike> likedArticles = articleLikeMapper
          .selectList(likeQw);

      // 闂傚倸鍊搁崐椋庣矆娴ｈ櫣绀婂┑鐘插亞閻掔晫鎲歌箛鏇燁潟闁绘劕顕弧鈧梺鎼炲劀閸ヮ煉绱┑鐘垫暩閸嬫稑螣婵犲啰顩叉繝濠傜墛鐎氬懘鏌ｉ弬鍨倯闁绘挸绻愰…鍧楁嚋濞堣法鍔烽梺鍛娚戦惄顖炲蓟濞戙垹围闁告侗鍙庢导鍐⒑閸濆嫮鐒跨紒缁樼箞瀹曟椽鍩€椤掍降浜滈柟鐑樺灥椤忊晝绱掗悩鍐插摵闁哄矉绲借灃闁逞屽墴閹冾煥閸忕偓绋栫粻娑樷槈濞嗗本瀚肩紓鍌氬€烽悞锕傛晝閳哄懏鍊垮Δ锝呭暞閻撴洟鏌嶉崫鍕偓缁樻櫠閻㈠憡鐓曢柍瑙勫劤娴?
      com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<com.smartlearing.smartlearning.modules.article.entity.ArticleCollect> collectQw = new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<>();
      collectQw.in("article_id", articleIds).eq("user_id", userId);
      List<com.smartlearing.smartlearning.modules.article.entity.ArticleCollect> collectedArticles = articleCollectMapper
          .selectList(collectQw);

      // 闂傚倸鍊搁崐椋庣矆娓氣偓楠炴牠顢曢敂缁樻櫈闂佸憡渚楅崹顏堝磻閹炬剚娼╅柣鎾抽椤偆绱撴担浠嬪摵闁圭懓娲悰顔碱潨閳ь剙鐣峰鍕闁绘艾顕惔濠囨⒒閸屾瑦绁版い顐㈩樀瀹曟洟骞庣粵瀣櫔濡炪倖鎸鹃崰鎾汇€呴崣澶堜簻闁哄稁鍋勬禒锕傛煟閹惧娲撮柡灞剧洴瀵挳濡搁妷銉ь啇闁诲孩绋掔换鍫濐潖?
      for (Long articleId : articleIds) {
        likedMap.put(articleId, false);
        collectedMap.put(articleId, false);
      }

      for (com.smartlearing.smartlearning.modules.article.entity.ArticleLike like : likedArticles) {
        likedMap.put(like.getArticleId(), true);
      }

      for (com.smartlearing.smartlearning.modules.article.entity.ArticleCollect collect : collectedArticles) {
        collectedMap.put(collect.getArticleId(), true);
      }
    } else if (articleIds != null) {
      // 闂傚倸鍊搁崐椋庣矆娓氣偓楠炴牠顢曢敂钘変罕濠电姴锕ょ€氼噣銆呴弻銉︾厽闁归偊鍘鹃妶鎾煛鐎ｎ亞效闁哄本娲樺鍕醇濠靛柈鈺傜箾鐎涙鐭婄紓宥咃躬瀵鏁撻悩鑼€為梺瀹犳〃閻掞箓鎮楁繝姘拺閻犲洩灏欑粻鍙夈亜閵娿儻韬€殿喖顭烽弫鎾绘偐閼碱剦妲版俊鐐€曠换鎰偓姘嚇閺佹劖寰勭€ｎ剙骞愰梺璇插嚱缂嶅棙绂嶅鍫濇辈闁绘棁娅ｇ壕鍏笺亜閺冨浂娼愭繛鍛躬閺岀喖顢欓崫鍕ㄥ亾濠靛绠栨繝濠傜墛閺呮悂鏌ｅΟ铏癸紞闁告瑥妫楅埞鎴︽倷閺夋垹浠稿銈庡幖濞差參骞冮悙鎼Ч閹艰揪绲块敍婊呯磽閸屾瑧鍔嶉柨姘舵煟韫囨搩鍤熼柍褜鍓濋～澶娒洪弽顓熷亯濠靛倻顭堢粻鏍ㄧ箾閸℃ɑ灏紒鐘垫暬閺岀喖鎮滃Ο铏逛化缂備浇浜崜纰糽se
      for (Long articleId : articleIds) {
        likedMap.put(articleId, false);
        collectedMap.put(articleId, false);
      }
    }

    result.put("liked", likedMap);
    result.put("collected", collectedMap);
    return result;
  }

    @Operation(summary = "文章接口")
  @PreAuthorize("isAuthenticated()")
  @PostMapping("/{id}/share")
  // 记录文章分享行为，并按渠道累计分享统计。
  public Map<String, Object> share(@PathVariable Long id, @RequestParam(required = false) String channel,
      @RequestParam(required = false) Long targetUserId) {
    Authentication auth = SecurityContextHolder.getContext().getAuthentication();
    Long userId = 0L;
    if (auth != null && auth.getPrincipal() != null) {
      try {
        userId = Long.parseLong(String.valueOf(auth.getPrincipal()));
      } catch (NumberFormatException ignored) {
      }
    }
    if (userId == null || userId <= 0) {
      return Map.of("success", false, "shareCount", 0);
    }

    ensureUserCanWrite(userId);

    // 濠电姴鐥夐弶搴撳亾濡や焦鍙忛柣鎴ｆ绾剧粯绻涢幋娆忕仼缁惧墽鎳撻埞鎴︽偐瀹曞浂鏆￠梺绋款儍閸婃繈寮婚悢鍛婄秶濡わ絽鍟宥夋⒑閸濆嫭濯奸柛鎾村哺楠炲牓濡搁妷顔藉缓闂佺硶鍓濋〃鍛达綖椤愶附鈷戦柛锔诲幗濞呮洖鈹戦悙鈺佷壕闂備礁鎼張顒勬儎椤栫偛鏋侀柛宀€鍋涙导鐘绘煕閺囥劌浜介柣搴㈠▕濮婄粯鎷呯粙娆炬闂佺粯鎸搁悧鎾崇暦鐟欏嫭缍囬柍鍝勫暟閻撴挻绻濋姀锝嗙【妞ゎ収鍓熷畷銉р偓锝庝憾閻斿棝鎮归搹鐟扮殤闁衡偓缂佹ǜ浜滈煫鍥ㄦ礀閺嬫垹绱掔紒妯肩疄濠殿喒鍋撻梺鎸庣箓濡盯濡撮幇顔剧＝濞达絽澹婂Σ鎼佹煟鎺抽崝鎴︾嵁?
    boolean alwaysCountShare = "message".equalsIgnoreCase(channel == null ? "" : channel.trim());
    com.smartlearing.smartlearning.modules.article.entity.ArticleShare existed = null;
    if (!alwaysCountShare) {
      com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<com.smartlearing.smartlearning.modules.article.entity.ArticleShare> qw = new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<>();
      qw.eq("article_id", id).eq("user_id", userId);
      if (channel != null && !channel.isBlank()) {
        qw.eq("channel", channel);
      }
      existed = articleShareMapper.selectOne(qw);
    }

    int shareCount = 0;
    if (existed == null) {
      com.smartlearing.smartlearning.modules.article.entity.ArticleShare s = new com.smartlearing.smartlearning.modules.article.entity.ArticleShare();
      s.setArticleId(id);
      s.setUserId(userId);
      s.setChannel(channel);
      try {
        articleShareMapper.insert(s);
      } catch (Exception ignored) {
      }

      // 闂傚倸鍊搁崐椋庣矆娓氣偓楠炴牠顢曢埛姘そ婵¤埖寰勭€ｎ亙妲愰梻渚€娼ц墝闁哄懏鐩幏鎴︽偄鐏忎焦鏂€闂佺粯锚瀵爼骞栭幇顓濈箚妞ゆ劧缍囬懓鍧楁煛鐏炲墽娲村┑锛勫厴婵偓闁斥晛鍟拌ぐ鍥煟閻斿摜鐭嬫繝銏∶…鍥晸閻樿尪鎽曞┑鐐村灟閸ㄥ湱绮婚幎鑺ョ厵閻庣數顭堥崜杈ㄤ繆椤愶絿娲存慨濠傤煼瀹曟帒袙閺夎法澧︾€殿喗鐓￠幃鈺侇啅椤斿吋顓?
      Article a = articleService.getById(id);
      if (a != null) {
        a.setShareCount((a.getShareCount() == null ? 0 : a.getShareCount()) + 1);
        articleService.updateById(a);
        shareCount = a.getShareCount();
      }
    } else {
      // 闂傚倷娴囬褍霉閻戣棄绠犻柟鎹愵嚙缁犵喖姊介崶顒€桅闁圭増婢樼粈鍐┿亜閺冨洦顥夊ù鐘讳憾濮婃椽妫冨ù銉ョ墦瀵彃鈽夐姀鐘殿唹闂佺厧鎽滈崑锝嗙濠婂嫨浜滈柟鎹愭硾閺嬪海绱掑锕€鎳愮壕濂告煃瑜滈崜姘嚗閸曨垰绠涙い鎺戝€块悰鎾绘⒒娴ｇ鏆遍柟纰卞亰瀹曟劘銇愰幒鎾充簵闂侀潧顧€婵″洨绮绘ィ鍐╃厱婵炲棗娴氬Σ鍝勵熆瑜庢繛濠囧蓟閺囥垹鐐婇柕濞垮劚椤帒螖閻橀潧浠﹂柨鏇樺灩閻ｅ嘲螣娓氼垰鏅犲銈嗘⒒閺咁偊鍩€椤掑浜版慨濠勭帛閹峰懘宕ㄦ繝鍌涙畼闂佹眹鍩勯崹杈╂暜閹烘洜浜遍梻浣告惈閸燁偊鎮ф繝鍥佸绻濋崶銊у帗闂佸憡绻傜€氼參宕宠ぐ鎺撶厸?
      Article a = articleService.getById(id);
      if (a != null) {
        shareCount = a.getShareCount() == null ? 0 : a.getShareCount();
      }
    }

    Map<String, Object> result = new HashMap<>();
    result.put("success", true);
    result.put("shareCount", shareCount);
    return result;
  }
  // 给候选文章累计行为分，用于信息流排序。
  private void addArticleBehaviorScore(java.util.Map<Long, Double> articleScore, Long articleId, double score) {
    if (articleScore == null || articleId == null || score <= 0D) {
      return;
    }
    articleScore.put(articleId, articleScore.getOrDefault(articleId, 0D) + score);
  }

  // 根据用户历史行为构建偏好标签集合。
  private java.util.Set<Long> buildPreferredTagIdsByBehavior(Long userId, int topN) {
    if (userId == null || userId <= 0 || topN <= 0) {
      return java.util.Collections.emptySet();
    }

    java.util.Map<Long, Double> articleScore = new java.util.HashMap<>();

    com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<com.smartlearing.smartlearning.modules.article.entity.UserEvent> viewQ = new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<>();
    viewQ.eq("user_id", userId).eq("event_type", "view").orderByDesc("id").last("limit 800");
    java.util.List<com.smartlearing.smartlearning.modules.article.entity.UserEvent> views = userEventMapper.selectList(viewQ);
    if (views != null) {
      for (int i = 0; i < views.size(); i++) {
        com.smartlearing.smartlearning.modules.article.entity.UserEvent event = views.get(i);
        if (event == null || event.getArticleId() == null) {
          continue;
        }
        int durationMs = event.getDurationMs() == null ? 0 : Math.max(event.getDurationMs(), 0);
        int cappedDuration = Math.min(durationMs, 180000);
        double durationFactor = Math.min(cappedDuration / 30000D, 4D);
        double recencyFactor = Math.max(0.35D, 1D - (i * 1.0D / 1000D));
        double score = (1.5D + durationFactor) * recencyFactor;
        addArticleBehaviorScore(articleScore, event.getArticleId(), score);
      }
    }

    com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<com.smartlearing.smartlearning.modules.article.entity.ArticleLike> likeQ = new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<>();
    likeQ.eq("user_id", userId).orderByDesc("id").last("limit 300");
    java.util.List<com.smartlearing.smartlearning.modules.article.entity.ArticleLike> likes = articleLikeMapper.selectList(likeQ);
    if (likes != null) {
      for (int i = 0; i < likes.size(); i++) {
        com.smartlearing.smartlearning.modules.article.entity.ArticleLike like = likes.get(i);
        if (like == null || like.getArticleId() == null) {
          continue;
        }
        double recencyFactor = Math.max(0.40D, 1D - (i * 1.0D / 500D));
        addArticleBehaviorScore(articleScore, like.getArticleId(), 6D * recencyFactor);
      }
    }

    com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<com.smartlearing.smartlearning.modules.article.entity.ArticleCollect> collectQ = new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<>();
    collectQ.eq("user_id", userId).orderByDesc("id").last("limit 300");
    java.util.List<com.smartlearing.smartlearning.modules.article.entity.ArticleCollect> collects = articleCollectMapper.selectList(collectQ);
    if (collects != null) {
      for (int i = 0; i < collects.size(); i++) {
        com.smartlearing.smartlearning.modules.article.entity.ArticleCollect collect = collects.get(i);
        if (collect == null || collect.getArticleId() == null) {
          continue;
        }
        double recencyFactor = Math.max(0.45D, 1D - (i * 1.0D / 500D));
        addArticleBehaviorScore(articleScore, collect.getArticleId(), 8D * recencyFactor);
      }
    }


    com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<com.smartlearing.smartlearning.modules.comment.entity.Comment> commentQ = new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<>();
    commentQ.eq("user_id", userId).orderByDesc("id").last("limit 300");
    java.util.List<com.smartlearing.smartlearning.modules.comment.entity.Comment> comments = commentMapper.selectList(commentQ);
    if (comments != null) {
      for (int i = 0; i < comments.size(); i++) {
        com.smartlearing.smartlearning.modules.comment.entity.Comment comment = comments.get(i);
        if (comment == null || comment.getArticleId() == null) {
          continue;
        }
        double recencyFactor = Math.max(0.45D, 1D - (i * 1.0D / 500D));
        addArticleBehaviorScore(articleScore, comment.getArticleId(), 5D * recencyFactor);
      }
    }
    com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<com.smartlearing.smartlearning.modules.article.entity.ArticleShare> shareQ = new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<>();
    shareQ.eq("user_id", userId).orderByDesc("id").last("limit 300");
    java.util.List<com.smartlearing.smartlearning.modules.article.entity.ArticleShare> shares = articleShareMapper.selectList(shareQ);
    if (shares != null) {
      for (int i = 0; i < shares.size(); i++) {
        com.smartlearing.smartlearning.modules.article.entity.ArticleShare share = shares.get(i);
        if (share == null || share.getArticleId() == null) {
          continue;
        }
        double recencyFactor = Math.max(0.45D, 1D - (i * 1.0D / 500D));
        addArticleBehaviorScore(articleScore, share.getArticleId(), 7D * recencyFactor);
      }
    }

    com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<Article> publishQ = new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<>();
    publishQ.eq("user_id", userId).eq("is_draft", 0).eq("is_deleted", 0).orderByDesc("id").last("limit 300");
    java.util.List<Article> publishedArticles = articleService.list(publishQ);
    if (publishedArticles != null) {
      for (int i = 0; i < publishedArticles.size(); i++) {
        Article published = publishedArticles.get(i);
        if (published == null || published.getId() == null) {
          continue;
        }
        double recencyFactor = Math.max(0.50D, 1D - (i * 1.0D / 500D));
        addArticleBehaviorScore(articleScore, published.getId(), 4D * recencyFactor);
      }
    }

    if (articleScore.isEmpty()) {
      return java.util.Collections.emptySet();
    }

    com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<com.smartlearing.smartlearning.modules.tag.entity.ArticleTag> atQ = new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<>();
    atQ.in("article_id", articleScore.keySet());
    java.util.List<com.smartlearing.smartlearning.modules.tag.entity.ArticleTag> articleTags = articleTagMapper.selectList(atQ);
    if (articleTags == null || articleTags.isEmpty()) {
      return java.util.Collections.emptySet();
    }

    java.util.Map<Long, Double> tagScore = new java.util.HashMap<>();
    for (com.smartlearing.smartlearning.modules.tag.entity.ArticleTag articleTag : articleTags) {
      if (articleTag == null || articleTag.getTagId() == null || articleTag.getArticleId() == null) {
        continue;
      }
      double articleWeight = articleScore.getOrDefault(articleTag.getArticleId(), 0D);
      if (articleWeight <= 0D) {
        continue;
      }
      Long tagId = articleTag.getTagId();
      tagScore.put(tagId, tagScore.getOrDefault(tagId, 0D) + articleWeight);
    }

    if (tagScore.isEmpty()) {
      return java.util.Collections.emptySet();
    }

    java.util.List<java.util.Map.Entry<Long, Double>> sorted = new java.util.ArrayList<>(tagScore.entrySet());
    sorted.sort((a, b) -> {
      int cmp = Double.compare(b.getValue(), a.getValue());
      if (cmp != 0) {
        return cmp;
      }
      return Long.compare(b.getKey(), a.getKey());
    });

    java.util.LinkedHashSet<Long> preferredTagIds = new java.util.LinkedHashSet<>();
    for (int i = 0; i < Math.min(topN, sorted.size()); i++) {
      java.util.Map.Entry<Long, Double> entry = sorted.get(i);
      if (entry.getValue() != null && entry.getValue() > 0D) {
        preferredTagIds.add(entry.getKey());
      }
    }
    return preferredTagIds;
  }
    @Operation(summary = "文章接口")
  @GetMapping("/feed")
  // 获取首页推荐信息流，支持游标翻页和个性化排序。
  public Map<String, Object> feed(@RequestParam(required = false) Long lastId,
      @RequestParam(required = false, defaultValue = "10") Integer limit) {
    Authentication auth = SecurityContextHolder.getContext().getAuthentication();
    Long userId = resolveCurrentUserId(auth);
    return userExperienceService.buildHomeFeed(userId, lastId, limit);
  }
    @Operation(summary = "文章接口")
  @GetMapping("/user/{userId}/feed")
  // 获取指定用户视角下的文章流数据。
  public Map<String, Object> userFeed(@PathVariable Long userId,
      @RequestParam(required = false) Long lastId,
      @RequestParam(required = false, defaultValue = "10") Integer limit) {
    int pageSize = (limit == null || limit <= 0 || limit > 50) ? 10 : limit;
    com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<Article> qw = new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<>();
    qw.eq("user_id", userId).orderByDesc("id");
    if (lastId != null && lastId > 0) {
      qw.lt("id", lastId);
    }
    com.baomidou.mybatisplus.extension.plugins.pagination.Page<Article> p = new com.baomidou.mybatisplus.extension.plugins.pagination.Page<>(
        1, pageSize);
    java.util.List<Article> records = articleService.page(p, qw).getRecords();

    enrichArticleMeta(records);

    Long nextLastId = (records == null || records.isEmpty()) ? null : records.get(records.size() - 1).getId();
    java.util.Map<String, Object> resp = new java.util.HashMap<>();
    resp.put("list", records);
    resp.put("nextLastId", nextLastId);
    return resp;
  }
    @Operation(summary = "文章接口")
  @PreAuthorize("isAuthenticated()")
  @GetMapping("/following/feed")
  // 获取关注用户发布的文章流。
  public IPage<Article> getFollowingArticles(
      Authentication auth,
      @RequestParam(defaultValue = "1") long page,
      @RequestParam(defaultValue = "10") long size) {
    Long userId = Long.parseLong(auth.getName());

    // 闂傚倸鍊搁崐椋庣矆娓氣偓瀹曘儳鈧綆鍠栫壕鍧楁煙閹増顥夐幖鏉戯躬閺屻倝鎳濋幍顔肩墯婵炲瓨绮岀紞濠囧蓟濞戙垹唯妞ゆ棁宕甸弳妤佺箾鐎涙鐭婄紓宥咃躬瀵鎮㈤悡搴ｇ暰閻熸粌绉瑰铏綇閵婏絼绨婚梺闈涚墕閹冲繘宕甸崶顒佺厸鐎光偓鐎ｎ剛袦闂佹寧绻勯崑銈夈€佸Δ鍛劦妞ゆ帊妞掔换鍡椕归悩宸剱闁绘挻娲熼弻宥夊传閸曨偀鍋撶拠瑁佽櫣鈧數纭堕崑鎾舵喆閸曨剛顦ㄥ銈冨妼閿曨亪鐛弽顑句汗闁圭儤绻冮弲婵嬫⒑閹稿海绠撴俊顐ｇ懇閹偓绺介崨濞炬嫽婵炶揪绲藉﹢鍗烇耿娴犲鐓曢柡鍌濇硶閻忛亶鏌嶈閸撴岸宕欒ぐ鎺戝偍濞寸姴顑呴悿楣冩偣鏉炴媽顒熼柛姘儏椤法鎹勯悮鏉戜紣闂佺粯绻冭摫缂佺粯绻堟慨鈧柨婵嗘閵嗘劙姊洪崫鍕⒈闁告挾鍠庨锝団偓鍦Х閻も偓濠电偞鍨堕悷褔宕㈤悽鍛婄厽閹艰揪绱曟禒娑㈡煛娴ｆ悶鍋㈤柟?
    com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<com.smartlearing.smartlearning.modules.user.entity.UserFollow> followQw = new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<>();
    followQw.eq("user_id", userId);
    java.util.List<com.smartlearing.smartlearning.modules.user.entity.UserFollow> followList = userFollowMapper
        .selectList(followQw);

    if (followList == null || followList.isEmpty()) {
      // 婵犵數濮烽弫鍛婃叏閻戝鈧倹绂掔€ｎ亞鍔﹀銈嗗坊閸嬫捇鏌涢悢閿嬪仴闁糕斁鍋撳銈嗗坊閸嬫挾绱撳鍜冭含妤犵偛鍟灒閻犲洩灏欑粣鐐寸節閻㈤潧浠ч柛瀣崌閹繝濮€閵堝棌鎷洪梺鍝勫€堕崕鎻掆枍閸涘瓨鐓曢柣鏇氱閻忥絿绱掗纰辩吋妤犵偞甯掕灃濞达絽鎼獮鍫ユ⒒婵犲骸浜滄繛璇у閸犲﹤顓兼径瀣户濡炪倕绻愰悧濠囨偂濞戞◤褰掓晲閸涱喗鍎撴繛瀵稿婵″洨妲愰幒妤€纾兼繛鎴烆焽椤戝倿姊洪悷鏉挎Щ妞ゆ垵鎳橀幃楣冩倻閽樺鍊為梺瀹狀嚃閸擄箓宕㈤悾灞惧床婵炴垶鍩冮崑鎾斥槈濞嗘鍔烽梺娲诲幖閻倿骞冨Ο璺ㄧ杸閻庯綆浜滈‖瀣攽閳ュ啿绾ч柛鏃€娲熼崺鐐哄箣閿曗偓閻愬﹪鏌曟繛鍨偓鏍船婢舵劖鈷掑ù锝呮啞閹牓鏌涙繝鍌涜础闁逞屽墰閻熸娊宕ㄩ婊呭姸闂備線鈧偛鑻晶鎵磼鏉堛劍灏伴柟宄版噹椤垻浠︾粵瀣╃磾闂傚倷绀佸﹢閬嶅煕閸儱纾诲┑鐘插€婚弳锔炬喐閻楀牆淇柡浣稿€块弻娑㈠焺閸忕媭浜濈粋?
      return new Page<>(page, size);
    }

    // 闂傚倸鍊搁崐椋庣矆娴ｉ潻鑰块弶鍫氭櫅閸ㄦ繃銇勯弽顐粶缂佲偓婢舵劖鐓涢柛銈呯埣椤ｏ箑效濡ゅ懏鈷戦柟鑲╁仜閸旀挳鏌涢幘瀵告噮缂侇喖鐗撳畷鎺楁倷鐎电寮伴梻濠庡亜濞村嫮寰婇懞銉ь洸婵犻潧顑嗛悡娑㈡煕閳╁喚娈樺褝绠撻弻鈥崇暆鐎ｎ剛袦闂佹寧绻勯崑銈夈€佸Δ鍛劦妞ゆ帊妞掔换鍡椕归悩宸剱闁绘挻娲熼弻宥夊传閸曨偀鍋撶拠瑁佹椽骞橀鐣屽幍濡炪倖鐗楅懝楣冨汲閿濆洠鍋撶憴鍕闁荤啿鏅犳俊鎾礃椤曞懏鏅滈梺鍓插亞閸犳捇宕㈤柆宥嗏拺闁革富鍘奸崝瀣煙鐏忔牗娅呴柍缁樻尭閳诲酣骞樼€电甯?
    java.util.List<Long> followedUserIds = followList.stream()
        .map(com.smartlearing.smartlearning.modules.user.entity.UserFollow::getFollowUserId)
        .collect(java.util.stream.Collectors.toList());

    // 闂傚倸鍊搁崐椋庣矆娓氣偓楠炴牠顢曢妶鍡椾粡濡炪倖鍔х粻鎴犲閸ф鐓欑紓浣靛灩濞呮﹢鏌℃担鍓插剱濞ｅ洤锕俊鍫曞礋椤撶偛顬夊┑鐐茬摠閸ゅ酣宕愰弽顐ｅ床婵炴垯鍨归獮銏′繆閵堝嫮鍔嶇€规洘濞婂娲传閸曨偒浠奸梺绋匡工濞尖€愁嚕婵犳碍鏅插鑸电〒缁嬪繐顪冮妶鍡楀潑闁稿鎸搁埞鎴﹀灳閼碱剛鐓撻梺鍝勬湰閻╊垶宕洪敓鐘茬＜婵犲﹤瀚崹閬嶆⒒娴ｇ瓔鍤冮柛銊ゅ嵆瀹曨垶寮堕幋鐘虫闂佺粯姊婚埛鍫ュ极閸℃褰掓晲閸稈鍋撻埀顒勬煕鐎ｎ偅宕屾い銏＄懇瀹曟粏顦撮柨娑欑矒濮婃椽宕崟顐ｆ闂佺锕ラ幃鍌炪€侀幘璇茬闁告挷鑳堕敍婊堟煛婢跺﹦澧戦柛鏂块叄楠炲﹪宕堕埞鎯т壕閻熸瑥瀚粚璺ㄧ磽瀹ュ嫮绐旈柕鍡曠窔瀵噣宕煎┑鍡欑崺婵＄偑鍊栧Λ渚€锝炴径鎰€堕柛鎰典簽绾句粙鏌涚仦鍓ф噯妞ゆ柨顦甸弻娑氣偓锝庡亝瀹曞矂鏌＄仦鍓р槈闁宠鍨垮畷鍗炍旀繝浣瑰亝闂傚倷鐒﹂幃鍫曞磹閺嶎偅鏆滈柨鐔哄Т閽冪喐绻涢幋鐐冩岸寮告惔銊︾厵闂侇叏绠戞晶鏉棵归悩宸殶缂佽鲸鎸婚幏鍛喆閸曘劍瀚介梻浣侯焾缁绘垿鏁冮姀銈囧祦闁糕剝绋戠粈鍐┿亜閺冨洤浜规い锔垮嵆濮婃椽宕ㄦ繝鍐ㄧ煯闂佺厧鍟块悥鑹版?
    com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<Article> articleQw = new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<>();
    articleQw.in("user_id", followedUserIds)
        .eq("is_draft", 0)
        .eq("is_deleted", 0)
        .orderByDesc("create_time");

    IPage<Article> pageResult = articleService.page(new Page<>(page, size), articleQw);
    enrichArticleMeta(pageResult.getRecords());
    return pageResult;
  }
    @Operation(summary = "文章接口")
  @PostMapping("/{id}/expose")
  // 记录文章曝光事件，用于推荐与统计。
  public boolean expose(@PathVariable Long id) {
    Authentication auth = SecurityContextHolder.getContext().getAuthentication();
    Long userId = 0L;
    if (auth != null && auth.getPrincipal() != null) {
      try {
        userId = Long.parseLong(String.valueOf(auth.getPrincipal()));
      } catch (NumberFormatException ignored) {
      }
    }
    com.smartlearing.smartlearning.modules.article.entity.UserEvent e = new com.smartlearing.smartlearning.modules.article.entity.UserEvent();
    e.setArticleId(id);
    e.setUserId(userId);
    e.setEventType("expose");
    e.setDurationMs(0);
    try {
      userEventMapper.insert(e);
    } catch (Exception ignored) {
    }
    return true;
  }
    @Operation(summary = "文章接口")
  @PostMapping("/{id}/view")
  // 记录文章阅读事件与停留时长，并返回最新阅读数。
  public Map<String, Object> view(@PathVariable Long id,
      @RequestParam(required = false, defaultValue = "0") Integer durationMs) {
    Authentication auth = SecurityContextHolder.getContext().getAuthentication();
    Long userId = 0L;
    if (auth != null && auth.getPrincipal() != null) {
      try {
        userId = Long.parseLong(String.valueOf(auth.getPrincipal()));
      } catch (NumberFormatException ignored) {
      }
    }

    // 闂傚倸鍊峰ù鍥х暦閸偅鍙忛柟鎯板Г閸婂潡鏌ㄩ弴妤€浜惧銈庡幖閻忔繆鐏掗梺鍏肩ゴ閺呮繈藝椤栫偞鍊垫鐐茬仢閸旀碍銇勯敂鍨祮鐎规洘鍨挎俊鎼佸煛閸屾粌甯惧┑鐘垫暩婵鎹㈤幒妤佸仼闂侇剙绉甸悡鐔兼煙閹呮憼缂佲偓閳ь剟姊婚崶褜妲圭紒缁樼箖缁绘繈宕掑顓犱壕闂備胶顭堟鍝モ偓娑掓櫇閹广垹鈽夐姀鐘茶€块梺褰掑亰閸撴稒瀵奸崼銉﹀€甸悷娆忓缁€澶嬬箾閸滃啰绉柛鈹惧亾濡炪倖甯掗敃锔剧矓閻㈠憡鐓曢柟鎯ь嚟閹冲嫮绱?
    com.smartlearing.smartlearning.modules.article.entity.UserEvent e = new com.smartlearing.smartlearning.modules.article.entity.UserEvent();
    e.setArticleId(id);
    e.setUserId(userId);
    e.setEventType("view");
    e.setDurationMs(durationMs == null ? 0 : durationMs);
    try {
      userEventMapper.insert(e);
    } catch (Exception ignored) {
    }

    // 闂傚倸鍊搁崐椋庣矆娓氣偓楠炴牠顢曢埛姘そ婵¤埖寰勭€ｎ亙妲愰梻渚€娼ц墝闁哄懏鐩幏鎴︽偄鐏忎焦鏂€闂佺粯锚瀵爼骞栭幇顓濈箚妞ゆ劧缍囬懓鍧楁煛鐏炲墽娲村┑锛勫厴婵偓闁斥晛鍟拌ぐ鍥煟閻斿摜鐭屽褎顨堥埀顒傜懗閸涱喖搴婂┑鐐村灟閸ㄥ湱鐥閺岀喓鈧數顭堝暩濡炪倖姊归崹鐢糕€旈崘顔嘉ч幖绮光偓鑼泿缂傚倷绀侀ˇ顖滅礊婵犲偆鍤?
    Article article = articleService.getById(id);
    if (article != null) {
      article.setViewCount((article.getViewCount() == null ? 0 : article.getViewCount()) + 1);
      articleService.updateById(article);

      // 闂傚倸鍊风粈渚€骞栭位鍥敃閿曗偓閻ょ偓绻濇繝鍌滃闁藉啰鍠栭弻鏇熺箾閸喖澹勫┑鐐叉▕娴滄粓宕橀埀顒€顪冮妶鍡樺暗闁稿绋戦悾鐢稿幢濞戞瑧鍘介柟鍏肩暘閸ㄥ鍩婇弴銏″珔闂侇剙绉甸悡鐔兼煙缂併垹鐏犲ù婊堢畺濮婂宕掑▎鎴М闂佺顕滅换婵嬪箠濠靛绠氭い顒婄磿閹虫捇鎮鹃敓鐘茬闁惧浚鍋嗘禍鏍⒒娴ｇ儤鍤€闁宦板妿濞嗐垺顦版惔銏犲幑闂佸憡渚楅崹鎶藉级缁嬪簱鏀芥い鏃傜叓椤忓牆瑙﹂悗锝庡墰缁€濠勨偓鍏夊亾闁告洦鍏橀幏?
      Map<String, Object> result = new HashMap<>();
      result.put("viewCount", article.getViewCount());
      return result;
    }

    return Map.of("viewCount", 0);
  }
    @Operation(summary = "文章接口")
  @PostMapping("/ai/recommend-tags")
  // 根据标题和正文内容推荐可能合适的话题标签。
  public java.util.List<java.util.Map<String, Object>> recommendTags(
      @org.springframework.web.bind.annotation.RequestBody java.util.Map<String, String> body) {
    String title = body == null ? null : body.get("title");
    String content = body == null ? null : body.get("content");
    String titleSafe = title == null ? "" : title;
    String contentSafe = content == null ? "" : content;

    // 1) 闂傚倸鍊搁崐椋庣矆娴ｉ潻鑰块弶鍫氭櫅閸ㄦ繃銇勯弽顐粶缂佲偓婢舵劖鐓涢柛銈呯埣椤ｏ箑效濡ゅ懏鈷戦柟鑲╁仜閸旀挳鏌涢幘瀵告噧閾荤偞鎱ㄥ璇蹭壕闂佸搫鏈惄顖涗繆閻戠瓔鏁嶆繝濠傛噺濞堟椽姊?#闂傚倸鍊搁崐椋庣矆娓氣偓楠炴牠顢曢妶鍥╃厠闂佸搫顦伴崵姘洪鍕庘晠鏌嶉崫鍕舵敾闁哄懌鍨藉铏圭磼濡櫣浼囨繝娈垮枔閸婃繂顕ｉ弻銉晢闁告洦鍓欓埀顒€鐖奸弻锝夊箛椤栨稓銆愭繛瀛樼矊濠€杈╂閹烘柡鍋撻敐搴濇倣鐎规悶鍎甸弻宥夋寠婢舵ɑ鈻堝Δ鐘靛仦閿曘垽骞栬ぐ鎺濇晝闁挎繂鎳庢竟宥夋⒑鐠囧弶鍞夋い顐㈩樀閹椽寮撮悢缈犵矒闂佸憡绺块崕鎶芥儗濮樿埖鈷戞い鎺嗗亾缂佸鎸抽幃姗€骞庨懞銉у幈闂佸綊鍋婇崢鑲╁緤婵犳碍鐓?
    java.util.Set<String> hashNames = extractHashtags(titleSafe, contentSafe);

    // 2) 闂傚倸鍊搁崐椋庣矆娓氣偓楠炲鍨鹃幇浣圭稁缂傚倷鐒﹁摫闁告瑥绻橀弻鐔碱敍閿濆洣姹楅悷婊呭鐢帡鎮欐繝鍐︿簻闁瑰搫妫楁禍楣冩⒑閸涘﹤濮€闁稿鎹囧缁樻媴鐟欏嫬浠╅梺绋垮瘨閸ｏ絽顕ｉ弻銉ョ厸闁告侗鍘鹃ˇ顔碱渻閵堝棙纾甸柛瀣崌閺岀喖顢欓懖鈺冃ㄩ悗瑙勬礃閸庡ジ藝鐎电硶鍋撳☉娆戠疄婵﹥妞藉畷銊︾節閸屾粌濮查梻?
    java.util.List<com.smartlearing.smartlearning.modules.tag.entity.Tag> all = tagMapper.selectList(null);

    // 3) 婵犵數濮烽弫鎼佸磻閻愬搫鍨傞柛顐ｆ礀缁犳澘螖閿濆懎鏆欑痪鎯ф健閺屾洟宕煎┑鎰ч梺绋块閿曨亪寮诲澶婄厸濞达絽鎲″▓鍫曟⒑瀹曞洨甯涙慨濠傜秺婵＄敻宕熼鍓ф澑闂佸湱鍋撳娆忊枍瑜斿娲箹閻愭彃顫呴梺绋款儐閸旀危閹版澘绠抽柟瀛樻⒐椤秴鈹戦悙鍙夘棞缂佺粯甯¤棟闁靛鍎哄〒濠氭煏閸繃顥為悘蹇ｅ弮閺岀喖鎳為妷褏鐓傞梺鍛婂笚鐢偤骞忛悩璇茬煑闁稿本绋掗ˉ鍫ユ煕閳规儳浜炬俊鐐€栫敮鎺楀磹瑜版帩鏁冨ù鐘差儐閳锋垶銇勯幒鍡椾壕缂備礁顦顓犲垝閸儱骞㈡繛鎴炵懅閸橀亶姊虹€圭姵顥夋俊顐ｎ殜閻涱喖螣閼测晝锛滈梺褰掑亰閸欏骸鈻撳鍫熺厸閻忕偟纭堕崑鎾诲箛娴ｅ憡鍊梻浣告啞娓氭宕伴弽顓炲嚑闁绘ê妯婂〒濠氭煏閸繄绠抽悗浣冨亹缁辨帡顢欓悾灞惧櫑闂佷紮绲块崗妯讳繆閹间礁鐓涘ù锝勮閸氬懘姊绘担鍛婅础闁稿簺鍊曠叅闁哄稁鍘惧畵渚€鏌嶈閸撶喎顫?闂傚倸鍊搁崐鐑芥倿閿旈敮鍋撶粭娑樻噽閻瑩鏌熸潏鍓х暠閻庢艾顦伴妵鍕箳閹存繍浼岄梺杞扮濡瑧鎹㈠┑鍥╃瘈闁稿本绮岄。鍝勨攽閳藉棗浜濋柨鏇樺灲瀵鈽夐姀鐘栥劑鏌熺€涙绠撴い蹇婃櫆缁绘盯宕煎☉妯哄缂備胶绮惄顖炵嵁鐎ｎ喗鍊烽悗娑櫭崜顕€姊绘担鍛婂暈闁挎岸鏌涘顒夊剶妤?闂傚倸鍊搁崐鐑芥倿閿旈敮鍋撶粭娑樻噽閻瑩鏌熸潏楣冩闁稿孩顨呴湁闁挎繂鐗勯埀顑藉亾闂佺顑嗛幐鎼侊綖濠靛唯闁靛／鍌滅？闂?#闂傚倸鍊搁崐椋庣矆娓氣偓楠炲鏁嶉崟顓犵厯闂佸湱鍎ら〃鍛村垂閸屾稓绡€闂傚牊渚楅崕鎰版煕?+5
    java.util.Map<String, Double> nameToScore = new java.util.HashMap<>();
    java.util.Map<String, Long> nameToId = new java.util.HashMap<>();
    for (var t : all) {
      String name = t.getName();
      if (name == null || name.isBlank())
        continue;
      int titleHit = countOccurrences(titleSafe, name);
      int contentHit = countOccurrences(contentSafe, name);
      double score = titleHit * 3.0 + contentHit * 1.0;
      if (hashNames.contains(name))
        score += 5.0;
      if (score > 0) {
        nameToScore.put(name, score);
        nameToId.put(name, t.getId());
      }
    }

    // 4) 闂傚倸鍊峰ù鍥敋瑜忛幑銏ゅ箛椤旇棄搴婇梺褰掑亰閸庨潧鈽夊Ο閿嬬€婚棅顐㈡储閸庢挳鍩€椤掍礁顕滈柕鍥у楠炴﹢宕￠悙鍏告偅闂備礁婀遍幊鎾绘偉婵傜钃熼柡鍥╁枔缁犻箖鏌涢…鎴濇灈妞ゎ剙顑呴埞鎴﹀灳瀹曞洦鍕鹃梺绋匡攻缁诲牆顕ｇ拠娴嬫婵犲﹤鎳愰弶绋库攽閻愭潙鐏﹂柣鐕傜畵閹敻骞庨懞銉㈡嫼闂佺粯鎸稿ù閿嬬濞戙垺鐓曢柕濞垮劜閸嬨儲顨?#闂傚倸鍊搁崐椋庣矆娓氣偓楠炴牠顢曢妶鍥╃厠闂佸搫顦伴崵姘洪鍕庘晠鏌嶉崫鍕舵敾闁?婵犵數濮烽弫鎼佸磻閻愬搫鍨傞悹杞拌濞兼牕鈹戦悩瀹犲缂佹劖顨堥埀顒€绠嶉崕鍗灻洪妸褏鐭嗗┑鐘叉处閻撴盯鏌涢幇鍓佸埌濞存粌澧界槐鎾存媴閸撴彃鍓板銈忕畵濞佳囨偩閻戠瓔鏁冮柨鏇楀亾缂佲偓鐎ｎ喗鐓忓┑鐐茬仢閸旀瑥顭跨憴鍕闁宠鍨块幃娆撳矗婢舵ɑ锛侀梻浣烘嚀閹诧繝骞愰崘鑼殾闁硅揪绠戠粻濠氭煛婢跺鐏╃紒鎰仜閳规垿鎮欓弶鎴犱桓濠殿喗菧閸旀垼妫熼梺鍐叉惈閹冲繘鍩?id闂傚倸鍊搁崐鐑芥倿閿旈敮鍋撶粭娑樻噽閻瑩鏌熷▎鈥崇湴閸旀垿宕洪埀顒併亜閹烘垵鈧崵澹曟總绋跨骇闁割偅绋戞俊璺ㄧ磼閻樻剚鐒界紒杈ㄥ笚濞煎繘濡搁妷褏鎳嗛梻浣哥枃椤曆呪偓娑掓櫊楠炲棝寮崼鐔告珳闂佸憡渚楅崹鐗堟叏閺屻儲鈷掗柛灞剧懆閸忓瞼鐥鐐靛煟鐎殿喗鐓￠幃娆徝圭€ｎ偆鈧椽姊洪幐搴ｇ畵妞わ富鍙冮崺鈧い鎴ｆ硶缁愭梻鈧娲忛崝鎴濐嚕閸洖绠ｉ柣娆屽亾婵?
    for (String hn : hashNames) {
      nameToScore.put(hn, nameToScore.getOrDefault(hn, 0.0) + 4.0);
    }

    // 5) 闂傚倸鍊搁崐椋庣矆娴ｉ潻鑰块梺顒€绉寸壕鍧楁煏閸繃澶勯柡鍡樼矒閺岀喖鎮滃Ο娲绘⒖婵犳鍠涘▍鏇㈠Φ閸曨垰绠婚柛妤冨仧娴犲ジ姊哄ú璇插箺妞ゃ劌锕濠氬灳瀹曞洦娈煎銈嗘⒒閸樠囧几閵堝鐓涢悗锛卞啩澹?0
    java.util.List<java.util.Map.Entry<String, Double>> sorted = new java.util.ArrayList<>(nameToScore.entrySet());
    sorted.sort((a, b) -> Double.compare(b.getValue(), a.getValue()));
    java.util.List<java.util.Map<String, Object>> result = new java.util.ArrayList<>();
    int limit = Math.min(10, sorted.size());
    for (int i = 0; i < limit; i++) {
      String n = sorted.get(i).getKey();
      Double sc = sorted.get(i).getValue();
      java.util.Map<String, Object> m = new java.util.HashMap<>();
      m.put("name", n);
      m.put("id", nameToId.getOrDefault(n, null));
      m.put("score", sc);
      result.add(m);
    }
    return result;
  }

  // 统计子串在文本中的出现次数，供标签推荐评分使用。
  private int countOccurrences(String text, String sub) {
    if (text == null || text.isEmpty() || sub == null || sub.isEmpty())
      return 0;
    int count = 0, from = 0;
    while (true) {
      int idx = text.indexOf(sub, from);
      if (idx < 0)
        break;
      count++;
      from = idx + sub.length();
    }
    return count;
  }
}
