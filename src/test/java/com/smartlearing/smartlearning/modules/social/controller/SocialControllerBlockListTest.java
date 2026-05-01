package com.smartlearing.smartlearning.modules.social.controller;

import com.smartlearing.smartlearning.modules.notification.service.NotificationService;
import com.smartlearing.smartlearning.modules.user.dao.UserBlockMapper;
import com.smartlearing.smartlearning.modules.user.dao.UserFollowMapper;
import com.smartlearing.smartlearning.modules.user.dao.UserMapper;
import com.smartlearing.smartlearning.modules.user.entity.User;
import com.smartlearing.smartlearning.modules.user.entity.UserBlock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SocialControllerBlockListTest {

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
  void blockListReturnsBlockedUsersWithPagination() {
    Authentication authentication = new UsernamePasswordAuthenticationToken("7", null);

    UserBlock firstBlock = new UserBlock();
    firstBlock.setUserId(7L);
    firstBlock.setBlockedUserId(11L);

    UserBlock secondBlock = new UserBlock();
    secondBlock.setUserId(7L);
    secondBlock.setBlockedUserId(13L);

    User firstUser = new User();
    firstUser.setId(11L);
    firstUser.setUsername("alpha");
    firstUser.setNickname("Alpha");
    firstUser.setAvatar("/uploads/a.png");
    firstUser.setBio("bio-a");
    firstUser.setFollowerCount(12);
    firstUser.setFollowCount(5);

    User secondUser = new User();
    secondUser.setId(13L);
    secondUser.setUsername("beta");
    secondUser.setNickname("Beta");
    secondUser.setAvatar("/uploads/b.png");
    secondUser.setBio("bio-b");
    secondUser.setFollowerCount(18);
    secondUser.setFollowCount(9);

    when(blockMapper.selectList(any())).thenReturn(List.of(firstBlock, secondBlock));
    when(userMapper.selectList(any())).thenReturn(List.of(firstUser, secondUser));
    when(blockMapper.selectCount(any())).thenReturn(2L);

    Map<String, Object> result = controller.getBlockedUsers(1, 20, authentication);

    assertEquals(2, ((List<?>) result.get("list")).size());
    assertEquals(2L, result.get("total"));
    assertEquals(false, result.get("hasMore"));

    Map<?, ?> firstItem = (Map<?, ?>) ((List<?>) result.get("list")).get(0);
    assertEquals(11L, firstItem.get("id"));
    assertEquals("alpha", firstItem.get("username"));
    assertEquals("Alpha", firstItem.get("nickname"));
  }
}
