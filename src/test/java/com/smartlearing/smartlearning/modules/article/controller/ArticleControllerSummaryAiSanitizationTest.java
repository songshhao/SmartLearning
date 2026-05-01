package com.smartlearing.smartlearning.modules.article.controller;

import com.smartlearing.smartlearning.modules.article.entity.Article;
import com.smartlearing.smartlearning.modules.article.param.ArticleCreateRequest;
import com.smartlearing.smartlearning.modules.article.service.ArticleAssistantService;
import com.smartlearing.smartlearning.modules.article.service.ArticleService;
import com.smartlearing.smartlearning.modules.admin.service.SystemSettingsRuntimeService;
import com.smartlearing.smartlearning.modules.user.service.UserExperienceService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ArticleControllerSummaryAiSanitizationTest {

  private ArticleService articleService;
  private SystemSettingsRuntimeService systemSettingsRuntimeService;
  private ArticleController controller;

  @BeforeEach
  void setUp() {
    articleService = mock(ArticleService.class);
    systemSettingsRuntimeService = mock(SystemSettingsRuntimeService.class);
    ArticleAssistantService articleAssistantService = mock(ArticleAssistantService.class);
    when(systemSettingsRuntimeService.resolve()).thenReturn(new SystemSettingsRuntimeService.RuntimeSettings(
        "智学 AI 社区",
        "让学习、创作与协作在同一条工作流里完成闭环。",
        "open",
        78,
        512,
        true,
        true,
        true,
        false,
        java.util.List.of()
    ));

    controller = new ArticleController(
        articleService,
        mock(com.smartlearing.smartlearning.modules.tag.dao.ArticleTagMapper.class),
        mock(com.smartlearing.smartlearning.modules.tag.dao.TagMapper.class),
        mock(com.smartlearing.smartlearning.modules.article.dao.ArticleLikeMapper.class),
        mock(com.smartlearing.smartlearning.modules.article.dao.ArticleCollectMapper.class),
        mock(com.smartlearing.smartlearning.modules.article.dao.UserEventMapper.class),
        mock(com.smartlearing.smartlearning.modules.article.dao.ArticleShareMapper.class),
        mock(com.smartlearing.smartlearning.modules.notification.service.NotificationService.class),
        mock(com.smartlearing.smartlearning.modules.admin.service.AdminRealtimeService.class),
        mock(com.smartlearing.smartlearning.modules.user.dao.UserMapper.class),
        mock(com.smartlearing.smartlearning.modules.user.dao.UserFollowMapper.class),
        mock(com.smartlearing.smartlearning.modules.comment.dao.CommentMapper.class),
        articleAssistantService,
        mock(UserExperienceService.class),
        systemSettingsRuntimeService
    );

    SecurityContextHolder.getContext().setAuthentication(
        new UsernamePasswordAuthenticationToken("1", null)
    );
  }

  @Test
  void createSanitizesImagesOutOfRequestedSummaryAi() {
    ArticleCreateRequest request = new ArticleCreateRequest();
    request.setTitle("摘要清洗");
    request.setContent("这里是正文内容。");
    request.setSummaryAi("保留文本 ![封面图](uploads/article/cover.jpg) <img src=\"/uploads/article/detail.jpg\" alt=\"detail\"> 收尾结论");

    doAnswer(invocation -> {
      Article article = invocation.getArgument(0);
      article.setId(11L);
      return true;
    }).when(articleService).save(any(Article.class));

    ArgumentCaptor<Article> articleCaptor = ArgumentCaptor.forClass(Article.class);

    assertDoesNotThrow(() -> controller.create(request));

    org.mockito.Mockito.verify(articleService).save(articleCaptor.capture());

    String summaryAi = articleCaptor.getValue().getSummaryAi();
    assertTrue(summaryAi.contains("保留文本"));
    assertTrue(summaryAi.contains("收尾结论"));
    assertFalse(summaryAi.contains("!["));
    assertFalse(summaryAi.contains("<img"));
    assertFalse(summaryAi.contains("cover.jpg"));
    assertFalse(summaryAi.contains("detail.jpg"));
  }

  @Test
  void createUsesImageFreeContentFallbackWhenSummaryAiIsBlank() {
    ArticleCreateRequest request = new ArticleCreateRequest();
    request.setTitle("正文回退摘要");
    request.setContent("![封面图](uploads/article/cover.jpg)\n\n<img src=\"/uploads/article/detail.jpg\" alt=\"detail\">\n\n这是正文里的第一句总结。");

    doAnswer(invocation -> {
      Article article = invocation.getArgument(0);
      article.setId(12L);
      return true;
    }).when(articleService).save(any(Article.class));

    ArgumentCaptor<Article> articleCaptor = ArgumentCaptor.forClass(Article.class);

    assertDoesNotThrow(() -> controller.create(request));

    org.mockito.Mockito.verify(articleService).save(articleCaptor.capture());

    String summaryAi = articleCaptor.getValue().getSummaryAi();
    assertTrue(summaryAi.contains("这是正文里的第一句总结"));
    assertFalse(summaryAi.contains("!["));
    assertFalse(summaryAi.contains("<img"));
    assertFalse(summaryAi.contains("cover.jpg"));
    assertFalse(summaryAi.contains("detail.jpg"));
  }
}
