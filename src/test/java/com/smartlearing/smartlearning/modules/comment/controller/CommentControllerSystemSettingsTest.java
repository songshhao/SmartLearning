package com.smartlearing.smartlearning.modules.comment.controller;

import com.smartlearing.smartlearning.modules.admin.service.SystemSettingsRuntimeService;
import com.smartlearing.smartlearning.modules.article.dao.ArticleMapper;
import com.smartlearing.smartlearning.modules.comment.dao.CommentLikeMapper;
import com.smartlearing.smartlearning.modules.comment.dao.CommentMapper;
import com.smartlearing.smartlearning.modules.comment.param.CommentCreateRequest;
import com.smartlearing.smartlearning.modules.notification.service.NotificationService;
import com.smartlearing.smartlearning.modules.user.dao.UserMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CommentControllerSystemSettingsTest {

  private CommentMapper commentMapper;
  private NotificationService notificationService;
  private CommentLikeMapper commentLikeMapper;
  private ArticleMapper articleMapper;
  private UserMapper userMapper;
  private SystemSettingsRuntimeService systemSettingsRuntimeService;
  private CommentController controller;

  @BeforeEach
  void setUp() {
    commentMapper = mock(CommentMapper.class);
    notificationService = mock(NotificationService.class);
    commentLikeMapper = mock(CommentLikeMapper.class);
    articleMapper = mock(ArticleMapper.class);
    userMapper = mock(UserMapper.class);
    systemSettingsRuntimeService = mock(SystemSettingsRuntimeService.class);
    controller = new CommentController(
        commentMapper,
        notificationService,
        commentLikeMapper,
        articleMapper,
        userMapper,
        systemSettingsRuntimeService
    );
    SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken("7", null));
  }

  @Test
  void createCommentIsBlockedWhenCommentsDisabled() {
    when(systemSettingsRuntimeService.resolve()).thenReturn(new SystemSettingsRuntimeService.RuntimeSettings(
        "智学 AI 社区", "让学习、创作与协作在同一条工作流里完成闭环。", "open", 78, 512, false, true, true, false, java.util.List.of()
    ));

    CommentCreateRequest request = new CommentCreateRequest();
    request.setArticleId(1L);
    request.setContent("测试评论");

    IllegalArgumentException error = assertThrows(IllegalArgumentException.class, () -> controller.create(request));
    assertEquals("当前站点已关闭评论功能", error.getMessage());
  }
}
