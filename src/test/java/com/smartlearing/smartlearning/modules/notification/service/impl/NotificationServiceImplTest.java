package com.smartlearing.smartlearning.modules.notification.service.impl;

import com.smartlearing.smartlearning.modules.admin.service.SystemSettingsRuntimeService;
import com.smartlearing.smartlearning.modules.notification.dao.NotificationMapper;
import com.smartlearing.smartlearning.modules.notification.entity.Notification;
import com.smartlearing.smartlearning.modules.otp.service.MailService;
import com.smartlearing.smartlearning.modules.user.dao.UserMapper;
import com.smartlearing.smartlearning.modules.user.entity.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.messaging.simp.SimpMessagingTemplate;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class NotificationServiceImplTest {

  private NotificationMapper notificationMapper;
  private SimpMessagingTemplate messagingTemplate;
  private SystemSettingsRuntimeService systemSettingsRuntimeService;
  private UserMapper userMapper;
  private MailService mailService;
  private NotificationServiceImpl notificationService;

  @BeforeEach
  void setUp() {
    notificationMapper = mock(NotificationMapper.class);
    messagingTemplate = mock(SimpMessagingTemplate.class);
    systemSettingsRuntimeService = mock(SystemSettingsRuntimeService.class);
    userMapper = mock(UserMapper.class);
    mailService = mock(MailService.class);
    notificationService = new NotificationServiceImpl(
        notificationMapper,
        messagingTemplate,
        systemSettingsRuntimeService,
        userMapper,
        mailService,
        "noreply@test.com"
    );
  }

  @Test
  void notifyArticleLikeSkipsInAppNotificationWhenMessageNotifyDisabledButStillSendsEmail() {
    when(systemSettingsRuntimeService.resolve()).thenReturn(new SystemSettingsRuntimeService.RuntimeSettings(
        "智学 AI 社区",
        "让学习、创作与协作在同一条工作流里完成闭环。",
        "open",
        78,
        512,
        true,
        true,
        false,
        false,
        List.of()
    ));
    User targetUser = new User();
    targetUser.setId(2L);
    targetUser.setEmail("learner@example.com");
    when(userMapper.selectById(2L)).thenReturn(targetUser);

    notificationService.notifyArticleLike(1L, 2L, 8L);

    verify(notificationMapper, never()).insert(any(Notification.class));
    verify(messagingTemplate, never()).convertAndSendToUser(any(), any(), any());
    verify(mailService).sendPlain(
        eq("noreply@test.com"),
        eq("learner@example.com"),
        contains("智学 AI 社区"),
        contains("你的文章收到了新的点赞。")
    );
  }

  @Test
  void notifyArticleLikePersistsAndPushesWhenMessageNotifyEnabled() {
    when(systemSettingsRuntimeService.resolve()).thenReturn(new SystemSettingsRuntimeService.RuntimeSettings(
        "智学 AI 社区",
        "让学习、创作与协作在同一条工作流里完成闭环。",
        "open",
        78,
        512,
        true,
        false,
        true,
        false,
        List.of()
    ));
    doAnswer(invocation -> {
      Notification notification = invocation.getArgument(0);
      notification.setId(18L);
      return 1;
    }).when(notificationMapper).insert(any(Notification.class));

    notificationService.notifyArticleLike(1L, 2L, 8L);

    ArgumentCaptor<Notification> notificationCaptor = ArgumentCaptor.forClass(Notification.class);
    verify(notificationMapper).insert(notificationCaptor.capture());
    verify(messagingTemplate).convertAndSendToUser(eq("2"), eq("/queue/notifications"), any());
    verify(mailService, never()).sendPlain(any(), any(), any(), any());
    assertEquals("ARTICLE_LIKE", notificationCaptor.getValue().getType());
    assertEquals("你的文章收到了新的点赞。", notificationCaptor.getValue().getContent());
    assertTrue(notificationCaptor.getValue().getIsRead() == 0);
  }
}
