package com.smartlearing.smartlearning.modules.user.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.smartlearing.smartlearning.modules.article.dao.ArticleCollectMapper;
import com.smartlearing.smartlearning.modules.article.dao.ArticleLikeMapper;
import com.smartlearing.smartlearning.modules.article.dao.ArticleShareMapper;
import com.smartlearing.smartlearning.modules.article.dao.UserEventMapper;
import com.smartlearing.smartlearning.modules.article.entity.ArticleCollect;
import com.smartlearing.smartlearning.modules.article.entity.ArticleLike;
import com.smartlearing.smartlearning.modules.article.entity.Article;
import com.smartlearing.smartlearning.modules.article.entity.UserEvent;
import com.smartlearing.smartlearning.modules.article.service.ArticleService;
import com.smartlearing.smartlearning.modules.comment.dao.CommentMapper;
import com.smartlearing.smartlearning.modules.tag.dao.ArticleTagMapper;
import com.smartlearing.smartlearning.modules.tag.dao.TagMapper;
import com.smartlearing.smartlearning.modules.tag.entity.ArticleTag;
import com.smartlearing.smartlearning.modules.tag.entity.Tag;
import com.smartlearing.smartlearning.modules.user.dao.UserMapper;
import com.smartlearing.smartlearning.modules.user.entity.User;
import com.smartlearing.smartlearning.modules.user.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class UserExperienceServiceImplHomeRankingTest {

  private ArticleService articleService;
  private ArticleCollectMapper articleCollectMapper;
  private ArticleLikeMapper articleLikeMapper;
  private CommentMapper commentMapper;
  private UserMapper userMapper;
  private UserEventMapper userEventMapper;
  private ArticleTagMapper articleTagMapper;
  private TagMapper tagMapper;
  private UserExperienceServiceImpl service;

  @BeforeEach
  void setUp() {
    articleService = mock(ArticleService.class);
    articleCollectMapper = mock(ArticleCollectMapper.class);
    articleLikeMapper = mock(ArticleLikeMapper.class);
    userEventMapper = mock(UserEventMapper.class);
    ArticleShareMapper articleShareMapper = mock(ArticleShareMapper.class);
    articleTagMapper = mock(ArticleTagMapper.class);
    tagMapper = mock(TagMapper.class);
    commentMapper = mock(CommentMapper.class);
    userMapper = mock(UserMapper.class);
    UserService userService = mock(UserService.class);

    service = new UserExperienceServiceImpl(
        articleService,
        articleCollectMapper,
        articleLikeMapper,
        userEventMapper,
        articleShareMapper,
        articleTagMapper,
        tagMapper,
        commentMapper,
        userMapper,
        userService
    );
  }

  @Test
  void buildHomeFeedUsesValidDwellTimeAsWeakSignal() {
    Article dwellMatched = createArticle(102L, 7L, "结构化学习设计", "article", 8, 1, 0, LocalDateTime.now().minusHours(18));
    Article freshGeneral = createArticle(101L, 8L, "最新社区速报", "article", 2, 0, 0, LocalDateTime.now().minusHours(1));
    Article hotGeneric = createArticle(100L, 9L, "全站热门回顾", "article", 40, 12, 5, LocalDateTime.now().minusDays(3));

    when(articleService.list(ArgumentMatchers.any(QueryWrapper.class))).thenReturn(List.of(freshGeneral, dwellMatched, hotGeneric));

    when(commentMapper.selectCount(ArgumentMatchers.any(QueryWrapper.class)))
        .thenReturn(1L, 1L, 12L);

    when(userEventMapper.selectList(ArgumentMatchers.any(QueryWrapper.class))).thenReturn(List.of(
        createViewEvent(9L, 102L, 90000),
        createViewEvent(9L, 102L, 45000),
        createViewEvent(9L, 100L, 2000)
    ));

    when(articleTagMapper.selectList(ArgumentMatchers.any(QueryWrapper.class))).thenReturn(List.of(
        createArticleTag(102L, 1L),
        createArticleTag(100L, 2L),
        createArticleTag(101L, 3L)
    ));

    when(tagMapper.selectBatchIds(ArgumentMatchers.anyCollection())).thenReturn(List.of(
        createTag(1L, "学习设计"),
        createTag(2L, "社区热榜"),
        createTag(3L, "每日资讯")
    ));

    when(userMapper.selectById(7L)).thenReturn(createUser(7L, "学习设计师"));
    when(userMapper.selectById(8L)).thenReturn(createUser(8L, "资讯播报员"));
    when(userMapper.selectById(9L)).thenReturn(createUser(9L, "社区编辑"));

    Map<String, Object> result = service.buildHomeFeed(9L, null, 3);

    @SuppressWarnings("unchecked")
    List<Article> records = (List<Article>) result.get("list");

    assertEquals(3, records.size());
    assertEquals(102L, records.get(0).getId());
  }

  @Test
  void buildHomeFeedPaginationDoesNotSkipRankedArticlesOutsideFirstPageMinId() {
    Article newest = createArticle(400L, 7L, "最新文章", "article", 3, 0, 0, LocalDateTime.now().minusHours(1));
    Article middle = createArticle(300L, 8L, "中间文章", "article", 2, 0, 0, LocalDateTime.now().minusHours(2));
    Article olderHot = createArticle(200L, 9L, "高分旧文章", "article", 6, 0, 0, LocalDateTime.now().minusHours(3));
    Article oldestTop = createArticle(100L, 10L, "浏览时长拉高的最旧文章", "article", 4, 0, 0, LocalDateTime.now().minusHours(4));

    when(articleService.list(ArgumentMatchers.any(QueryWrapper.class))).thenReturn(List.of(
        newest,
        middle,
        olderHot,
        oldestTop
    ));

    when(commentMapper.selectCount(ArgumentMatchers.any(QueryWrapper.class)))
        .thenReturn(0L, 0L, 0L, 0L);

    when(userEventMapper.selectList(ArgumentMatchers.any(QueryWrapper.class))).thenReturn(List.of(
        createViewEvent(9L, 100L, 180000)
    ));

    when(articleTagMapper.selectList(ArgumentMatchers.any(QueryWrapper.class))).thenReturn(List.of(
        createArticleTag(400L, 1L),
        createArticleTag(300L, 1L),
        createArticleTag(200L, 1L),
        createArticleTag(100L, 1L)
    ));

    when(tagMapper.selectBatchIds(ArgumentMatchers.anyCollection())).thenReturn(List.of(
        createTag(1L, "知识分享")
    ));

    when(userMapper.selectById(7L)).thenReturn(createUser(7L, "作者A"));
    when(userMapper.selectById(8L)).thenReturn(createUser(8L, "作者B"));
    when(userMapper.selectById(9L)).thenReturn(createUser(9L, "作者C"));
    when(userMapper.selectById(10L)).thenReturn(createUser(10L, "作者D"));

    Map<String, Object> firstPage = service.buildHomeFeed(9L, null, 2);
    @SuppressWarnings("unchecked")
    List<Article> firstRecords = (List<Article>) firstPage.get("list");
    Long nextCursor = (Long) firstPage.get("nextLastId");

    assertEquals(2, firstRecords.size());
    assertNotNull(nextCursor);

    Map<String, Object> secondPage = service.buildHomeFeed(9L, nextCursor, 2);
    @SuppressWarnings("unchecked")
    List<Article> secondRecords = (List<Article>) secondPage.get("list");

    List<Long> allIds = new ArrayList<>();
    allIds.addAll(firstRecords.stream().map(Article::getId).toList());
    allIds.addAll(secondRecords.stream().map(Article::getId).toList());

    assertEquals(4, allIds.size());
    assertEquals(4, new LinkedHashSet<>(allIds).size());
    assertEquals(new LinkedHashSet<>(List.of(200L, 400L, 300L, 100L)), new LinkedHashSet<>(allIds));
  }

  @Test
  void buildHomeFeedKeepsStrongAiMatchesAheadWhenNewestVideoLacksEnoughWeight() {
    Article hiddenAiPreference = createArticle(101L, 31L, "隐藏偏好样本-AI 作业讲评模板库", "ai_article", 2, 1, 0,
        LocalDateTime.now().minusDays(15));
    hiddenAiPreference.setIsDraft(2);

    Article hiddenLessonPreference = createArticle(102L, 32L, "隐藏偏好样本-课堂复盘提问串联模板", "ai_article", 1, 0, 0,
        LocalDateTime.now().minusDays(12));
    hiddenLessonPreference.setIsDraft(2);

    Article latestLowHeatVideo = createArticle(700L, 21L, "【排序验证F】今晚刚发：运镜修正 3 动作，录课不再晃", "video",
        1, 0, 0, LocalDateTime.now().minusMinutes(20));
    Article topAiGuide = createArticle(690L, 22L, "【排序验证A】AI 学习路径拆解：3 天搭起期中复习框架", "ai_article",
        34, 12, 5, LocalDateTime.now().minusHours(6));
    Article secondAiGuide = createArticle(680L, 23L, "【排序验证B】AI 批改提示词模板：让学生先会改再会背", "ai_article",
        26, 10, 4, LocalDateTime.now().minusHours(10));
    Article lessonArticle = createArticle(670L, 24L, "【排序验证C】晚自习社群打卡 SOP：班级群怎么带", "article",
        12, 4, 1, LocalDateTime.now().minusHours(7));
    Article genericFreshArticle = createArticle(660L, 25L, "【排序验证G】跨班作业讲评 Checklist：老师如何 10 分钟完成一轮反馈", "article",
        10, 2, 1, LocalDateTime.now().minusHours(2));
    Article hotVideo = createArticle(650L, 26L, "【排序验证D】视频封面三段式：教育类短视频点击率优化", "video",
        70, 16, 12, LocalDateTime.now().minusHours(4));
    Article staleHotRoundup = createArticle(640L, 27L, "【排序验证E】社区热榜周报：本周最火的 7 个学习工具", "article",
        140, 16, 20, LocalDateTime.now().minusDays(4));

    when(articleService.list(ArgumentMatchers.any(QueryWrapper.class))).thenReturn(List.of(
        latestLowHeatVideo,
        topAiGuide,
        secondAiGuide,
        lessonArticle,
        genericFreshArticle,
        hotVideo,
        staleHotRoundup
    ));

    when(articleService.listByIds(ArgumentMatchers.anyCollection())).thenReturn(List.of(
        hiddenAiPreference,
        hiddenLessonPreference
    ));

    when(commentMapper.selectCount(ArgumentMatchers.any(QueryWrapper.class)))
        .thenReturn(0L, 5L, 4L, 3L, 1L, 5L, 6L);

    when(articleCollectMapper.selectList(ArgumentMatchers.any(QueryWrapper.class))).thenReturn(List.of(
        createCollect(99L, 101L)
    ));

    when(articleLikeMapper.selectList(ArgumentMatchers.any(QueryWrapper.class))).thenReturn(List.of(
        createLike(99L, 101L)
    ));

    when(userEventMapper.selectList(ArgumentMatchers.any(QueryWrapper.class))).thenReturn(List.of(
        createViewEvent(99L, 102L, 150000),
        createViewEvent(99L, 101L, 90000)
    ));

    when(articleTagMapper.selectList(ArgumentMatchers.any(QueryWrapper.class))).thenReturn(List.of(
        createArticleTag(101L, 1L),
        createArticleTag(101L, 2L),
        createArticleTag(102L, 2L),
        createArticleTag(700L, 3L),
        createArticleTag(690L, 1L),
        createArticleTag(690L, 2L),
        createArticleTag(680L, 1L),
        createArticleTag(680L, 2L),
        createArticleTag(670L, 2L),
        createArticleTag(650L, 3L),
        createArticleTag(640L, 4L)
    ));

    when(tagMapper.selectBatchIds(ArgumentMatchers.anyCollection())).thenReturn(List.of(
        createTag(1L, "AI 写作"),
        createTag(2L, "学习设计"),
        createTag(3L, "视频创作"),
        createTag(4L, "社区热榜")
    ));

    when(userMapper.selectById(ArgumentMatchers.anyLong())).thenAnswer(invocation -> {
      Long id = invocation.getArgument(0);
      if (Long.valueOf(99L).equals(id)) {
        User viewer = createUser(99L, "排序验证体验号");
        viewer.setOccupation("AI 培训教练");
        return viewer;
      }
      return createUser(id, "作者-" + id);
    });

    Map<String, Object> result = service.buildHomeFeed(99L, null, 6);

    @SuppressWarnings("unchecked")
    List<Article> records = (List<Article>) result.get("list");

    assertEquals(List.of(690L, 680L, 670L, 650L, 660L, 640L),
        records.stream().map(Article::getId).toList());
    assertEquals(6L, result.get("nextLastId"));
  }

  private Article createArticle(Long id, Long userId, String title, String contentType,
      int likeCount, int collectCount, int shareCount, LocalDateTime createTime) {
    Article article = new Article();
    article.setId(id);
    article.setUserId(userId);
    article.setTitle(title);
    article.setContent(title + " 的正文内容");
    article.setContentType(contentType);
    article.setMediaType(contentType);
    article.setIsDraft(0);
    article.setIsDeleted(0);
    article.setLikeCount(likeCount);
    article.setCollectCount(collectCount);
    article.setShareCount(shareCount);
    article.setCreateTime(createTime);
    return article;
  }

  private UserEvent createViewEvent(Long userId, Long articleId, int durationMs) {
    UserEvent event = new UserEvent();
    event.setUserId(userId);
    event.setArticleId(articleId);
    event.setEventType("view");
    event.setDurationMs(durationMs);
    return event;
  }

  private ArticleCollect createCollect(Long userId, Long articleId) {
    ArticleCollect collect = new ArticleCollect();
    collect.setUserId(userId);
    collect.setArticleId(articleId);
    return collect;
  }

  private ArticleLike createLike(Long userId, Long articleId) {
    ArticleLike like = new ArticleLike();
    like.setUserId(userId);
    like.setArticleId(articleId);
    return like;
  }

  private ArticleTag createArticleTag(Long articleId, Long tagId) {
    ArticleTag articleTag = new ArticleTag();
    articleTag.setArticleId(articleId);
    articleTag.setTagId(tagId);
    return articleTag;
  }

  private Tag createTag(Long id, String name) {
    Tag tag = new Tag();
    tag.setId(id);
    tag.setName(name);
    return tag;
  }

  private User createUser(Long id, String nickname) {
    User user = new User();
    user.setId(id);
    user.setNickname(nickname);
    return user;
  }
}
