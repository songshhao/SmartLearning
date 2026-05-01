package com.smartlearing.smartlearning.modules.article.controller;

import com.smartlearing.smartlearning.modules.admin.service.SystemSettingsRuntimeService;
import com.smartlearing.smartlearning.modules.article.param.ArticleCreateRequest;
import com.smartlearing.smartlearning.modules.article.service.ArticleAssistantService;
import com.smartlearing.smartlearning.modules.article.service.ArticleService;
import com.smartlearing.smartlearning.modules.user.service.UserExperienceService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ArticleControllerAuditKeywordsTest {

  private ArticleService articleService;
  private SystemSettingsRuntimeService systemSettingsRuntimeService;
  private ArticleController controller;

  @BeforeEach
  void setUp() {
    articleService = mock(ArticleService.class);
    systemSettingsRuntimeService = mock(SystemSettingsRuntimeService.class);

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
        mock(ArticleAssistantService.class),
        mock(UserExperienceService.class),
        systemSettingsRuntimeService
    );

    SecurityContextHolder.getContext().setAuthentication(
        new UsernamePasswordAuthenticationToken("1", null)
    );
  }

  @Test
  void createBlocksPublishingWhenContentHitsAuditKeyword() {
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
        List.of("违规课程售卖")
    ));

    ArticleCreateRequest request = new ArticleCreateRequest();
    request.setTitle("违规课程售卖经验分享");
    request.setContent("这是一篇命中了关键词的内容。");

    IllegalArgumentException error = assertThrows(IllegalArgumentException.class, () -> controller.create(request));

    assertEquals("内容命中审核关键词“违规课程售卖”，请修改后再提交", error.getMessage());
  }

  @Test
  void createAllowsSavingDraftEvenWhenContentHitsAuditKeyword() {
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
        List.of("违规课程售卖")
    ));
    doAnswer(invocation -> {
      com.smartlearing.smartlearning.modules.article.entity.Article article = invocation.getArgument(0);
      article.setId(21L);
      return true;
    }).when(articleService).save(org.mockito.ArgumentMatchers.any(com.smartlearing.smartlearning.modules.article.entity.Article.class));

    ArticleCreateRequest request = new ArticleCreateRequest();
    request.setTitle("违规课程售卖经验分享");
    request.setContent("这是一篇命中了关键词的内容。");
    request.setSaveAsDraft(true);

    controller.create(request);

    verify(articleService).save(org.mockito.ArgumentMatchers.any(com.smartlearing.smartlearning.modules.article.entity.Article.class));
  }
}
