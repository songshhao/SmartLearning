package com.smartlearing.smartlearning.modules.social.controller;

import com.smartlearing.smartlearning.modules.notification.service.NotificationService;
import com.smartlearing.smartlearning.modules.user.dao.UserBlockMapper;
import com.smartlearing.smartlearning.modules.user.dao.UserFollowMapper;
import com.smartlearing.smartlearning.modules.user.dao.UserMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SocialControllerBlockEventTest {

  private UserFollowMapper followMapper;
  private UserBlockMapper blockMapper;
  private NotificationService notificationService;
  private UserMapper userMapper;
  private SimpMessagingTemplate messagingTemplate;
  private SocialController controller;

  @BeforeEach
  void setUp() {
    followMapper = mock(UserFollowMapper.class);
    blockMapper = mock(UserBlockMapper.class);
    notificationService = mock(NotificationService.class);
    userMapper = mock(UserMapper.class);
    messagingTemplate = mock(SimpMessagingTemplate.class);

    controller = new SocialController(
        followMapper,
        blockMapper,
        notificationService,
        userMapper,
        messagingTemplate
    );
  }

  @Test
  void blockPushesRealtimeHintToBothUsers() {
    Authentication authentication = new UsernamePasswordAuthenticationToken("5", null);

    when(blockMapper.selectCount(any())).thenReturn(0L, 0L, 0L);
    when(blockMapper.insert(any())).thenReturn(1);

    assertTrue(controller.block(9L, authentication));

    verify(messagingTemplate).convertAndSendToUser(eq("5"), eq("/queue/errors"), any());
    verify(messagingTemplate).convertAndSendToUser(eq("9"), eq("/queue/errors"), any());
  }

  @Test
  void unblockPushesRealtimeHintToBothUsers() {
    Authentication authentication = new UsernamePasswordAuthenticationToken("5", null);

    when(blockMapper.selectCount(any())).thenReturn(0L, 0L);

    assertTrue(controller.unblock(9L, authentication));

    verify(blockMapper).delete(any());
    verify(messagingTemplate).convertAndSendToUser(eq("5"), eq("/queue/errors"), any());
    verify(messagingTemplate).convertAndSendToUser(eq("9"), eq("/queue/errors"), any());
  }
}
