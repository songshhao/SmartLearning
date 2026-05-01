package com.smartlearing.smartlearning.modules.article.controller;

import com.smartlearing.smartlearning.modules.admin.service.AdminRealtimeService;
import com.smartlearing.smartlearning.modules.admin.service.SystemSettingsRuntimeService;
import com.smartlearing.smartlearning.modules.article.entity.Article;
import com.smartlearing.smartlearning.modules.article.param.ArticleCreateRequest;
import com.smartlearing.smartlearning.modules.article.service.ArticleAssistantService;
import com.smartlearing.smartlearning.modules.article.service.ArticleService;
import com.smartlearing.smartlearning.modules.user.service.UserExperienceService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ArticleControllerAutoReviewThresholdTest {

  private ArticleService articleService;
  private SystemSettingsRuntimeService systemSettingsRuntimeService;
  private com.smartlearing.smartlearning.modules.tag.dao.ArticleTagMapper articleTagMapper;
  private com.smartlearing.smartlearning.modules.tag.dao.TagMapper tagMapper;
  private ArticleController controller;

  @BeforeEach
  void setUp() {
    articleService = mock(ArticleService.class);
    systemSettingsRuntimeService = mock(SystemSettingsRuntimeService.class);
    articleTagMapper = mock(com.smartlearing.smartlearning.modules.tag.dao.ArticleTagMapper.class);
    tagMapper = mock(com.smartlearing.smartlearning.modules.tag.dao.TagMapper.class);

    controller = new ArticleController(
        articleService,
        articleTagMapper,
        tagMapper,
        mock(com.smartlearing.smartlearning.modules.article.dao.ArticleLikeMapper.class),
        mock(com.smartlearing.smartlearning.modules.article.dao.ArticleCollectMapper.class),
        mock(com.smartlearing.smartlearning.modules.article.dao.UserEventMapper.class),
        mock(com.smartlearing.smartlearning.modules.article.dao.ArticleShareMapper.class),
        mock(com.smartlearing.smartlearning.modules.notification.service.NotificationService.class),
        mock(AdminRealtimeService.class),
        mock(com.smartlearing.smartlearning.modules.user.dao.UserMapper.class),
        mock(com.smartlearing.smartlearning.modules.user.dao.UserFollowMapper.class),
        mock(com.smartlearing.smartlearning.modules.comment.dao.CommentMapper.class),
        mock(ArticleAssistantService.class),
        mock(UserExperienceService.class),
        systemSettingsRuntimeService
    );

    SecurityContextHolder.getContext().setAuthentication(
        new UsernamePasswordAuthenticationToken("1", null)
    );
  }

  @Test
  void createPublishesImmediatelyWhenAutoReviewScoreMeetsThreshold() {
    when(systemSettingsRuntimeService.resolve()).thenReturn(runtimeSettings(78, List.of()));
    doAnswer(invocation -> {
      Article article = invocation.getArgument(0);
      article.setId(31L);
      return true;
    }).when(articleService).save(any(Article.class));

    ArticleCreateRequest request = new ArticleCreateRequest();
    request.setTitle("系统设计实践复盘");
    request.setContent(
        "第一段详细介绍这次重构的背景、目标和用户痛点，说明为什么要统一文章审核口径。\n\n"
            + "第二段继续展开实现细节，包括运行时配置读取、状态流转和内容校验策略，确保逻辑完整清晰。\n\n"
            + "第三段补充验收结果、回归测试和后续可调参数，确保整篇内容结构完整且信息密度足够。"
    );
    request.setCover("https://example.com/cover.png");
    request.setTagNames(List.of("架构设计", "内容审核"));

    Map<String, Object> response = controller.create(request);

    assertEquals(0, response.get("isDraft"));
    assertEquals("published", response.get("publishStatus"));
  }

  @Test
  void createKeepsArticlePendingWhenAutoReviewScoreIsBelowThreshold() {
    when(systemSettingsRuntimeService.resolve()).thenReturn(runtimeSettings(78, List.of()));
    doAnswer(invocation -> {
      Article article = invocation.getArgument(0);
      article.setId(32L);
      return true;
    }).when(articleService).save(any(Article.class));

    ArticleCreateRequest request = new ArticleCreateRequest();
    request.setTitle("随手记");
    request.setContent("今天简单记一下想法。");

    Map<String, Object> response = controller.create(request);

    assertEquals(1, response.get("isDraft"));
    assertEquals("pending_review", response.get("publishStatus"));
  }

  @Test
  void publishReevaluatesDraftAndWritesPublishedStatus() {
    when(systemSettingsRuntimeService.resolve()).thenReturn(runtimeSettings(70, List.of()));

    Article existed = new Article();
    existed.setId(56L);
    existed.setUserId(1L);
    existed.setIsDraft(2);
    existed.setTitle("草稿二次发布验证");
    existed.setContent(
        "这是一篇已经保存为草稿的长文，重新发布时也应该重新走自动审核阈值计算，"
            + "而不是无条件进入待审核。为了让分值足够稳定，这里补充较长的正文内容，"
            + "并且保持清晰完整的中文描述，方便测试自动公开分支。"
    );
    existed.setCover("https://example.com/draft-cover.png");
    existed.setSummaryAi("这是发布前已经生成好的摘要。");
    when(articleService.getById(56L)).thenReturn(existed);
    when(articleTagMapper.selectList(any())).thenReturn(List.of());
    when(articleService.updateById(any(Article.class))).thenReturn(true);

    ArgumentCaptor<Article> articleCaptor = ArgumentCaptor.forClass(Article.class);

    assertTrue(controller.publish(56L));

    verify(articleService).updateById(articleCaptor.capture());
    Article patched = articleCaptor.getValue();
    assertEquals(0, patched.getIsDraft());
    assertEquals("published", patched.getPublishStatus());
  }

  private SystemSettingsRuntimeService.RuntimeSettings runtimeSettings(int threshold, List<String> auditKeywords) {
    return new SystemSettingsRuntimeService.RuntimeSettings(
        "智学 AI 社区",
        "让学习、创作与协作在同一条工作流里完成闭环。",
        "open",
        threshold,
        512,
        true,
        true,
        true,
        false,
        auditKeywords
    );
  }
}
