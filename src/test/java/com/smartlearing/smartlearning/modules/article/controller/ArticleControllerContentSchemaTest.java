package com.smartlearing.smartlearning.modules.article.controller;

import com.smartlearing.smartlearning.modules.article.entity.Article;
import com.smartlearing.smartlearning.modules.article.param.ArticleCreateRequest;
import com.smartlearing.smartlearning.modules.article.service.ArticleAssistantService;
import com.smartlearing.smartlearning.modules.article.service.ArticleService;
import com.smartlearing.smartlearning.modules.admin.service.SystemSettingsRuntimeService;
import com.smartlearing.smartlearning.modules.user.service.UserExperienceService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ArticleControllerContentSchemaTest {

  private ArticleService articleService;
  private ArticleAssistantService articleAssistantService;
  private SystemSettingsRuntimeService systemSettingsRuntimeService;
  private ArticleController controller;

  @BeforeEach
  void setUp() {
    articleService = mock(ArticleService.class);
    articleAssistantService = mock(ArticleAssistantService.class);
    systemSettingsRuntimeService = mock(SystemSettingsRuntimeService.class);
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
  }

  @Test
  void createResponseIncludesContentShape() {
    SecurityContextHolder.getContext().setAuthentication(
        new UsernamePasswordAuthenticationToken("1", null)
    );

    ArticleCreateRequest request = new ArticleCreateRequest();
    request.setTitle("视频标题");
    request.setContent("视频简介");
    request.setMediaType("video");
    request.setVideoUrl("https://example.com/demo.mp4");

    doAnswer(invocation -> {
      Article article = invocation.getArgument(0);
      article.setId(9L);
      return true;
    }).when(articleService).save(any(Article.class));

    Map<String, Object> response = controller.create(request);

    assertEquals("video", response.get("contentType"));
    assertEquals("pending_review", response.get("publishStatus"));
    assertTrue(response.containsKey("mediaUrl"));
  }
}
