package com.smartlearing.smartlearning.modules.messaging.controller;

import com.smartlearing.smartlearning.modules.messaging.dao.GroupChatMapper;
import com.smartlearing.smartlearning.modules.messaging.dao.GroupMemberMapper;
import com.smartlearing.smartlearning.modules.messaging.dao.GroupMessageMapper;
import com.smartlearing.smartlearning.modules.messaging.dao.PrivateMessageMapper;
import com.smartlearing.smartlearning.modules.messaging.entity.GroupChat;
import com.smartlearing.smartlearning.modules.messaging.entity.GroupMember;
import com.smartlearing.smartlearning.modules.messaging.entity.GroupMessage;
import com.smartlearing.smartlearning.modules.messaging.entity.PrivateMessage;
import com.smartlearing.smartlearning.modules.messaging.service.PrivateConversationHiddenService;
import com.smartlearing.smartlearning.modules.studygroup.dao.StudyGroupProfileMapper;
import com.smartlearing.smartlearning.modules.user.dao.UserBlockMapper;
import com.smartlearing.smartlearning.modules.user.dao.UserMapper;
import com.smartlearing.smartlearning.modules.user.entity.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MessagingControllerOverviewTest {

  private SimpMessagingTemplate messagingTemplate;
  private GroupMessageMapper groupMessageMapper;
  private GroupChatMapper groupChatMapper;
  private GroupMemberMapper groupMemberMapper;
  private PrivateMessageMapper privateMessageMapper;
  private StudyGroupProfileMapper studyGroupProfileMapper;
  private UserMapper userMapper;
  private UserBlockMapper userBlockMapper;
  private PrivateConversationHiddenService privateConversationHiddenService;
  private MessagingController controller;

  @BeforeEach
  void setUp() {
    messagingTemplate = mock(SimpMessagingTemplate.class);
    groupMessageMapper = mock(GroupMessageMapper.class);
    groupChatMapper = mock(GroupChatMapper.class);
    groupMemberMapper = mock(GroupMemberMapper.class);
    privateMessageMapper = mock(PrivateMessageMapper.class);
    studyGroupProfileMapper = mock(StudyGroupProfileMapper.class);
    userMapper = mock(UserMapper.class);
    userBlockMapper = mock(UserBlockMapper.class);
    privateConversationHiddenService = mock(PrivateConversationHiddenService.class);

    controller = new MessagingController(
        messagingTemplate,
        groupMessageMapper,
        privateMessageMapper,
        groupChatMapper,
        groupMemberMapper,
        studyGroupProfileMapper,
        userMapper,
        userBlockMapper,
        privateConversationHiddenService
    );
  }

  @Test
  void overviewIncludesConversationsAndGroups() {
    Authentication authentication = new UsernamePasswordAuthenticationToken("5", null);

    when(privateConversationHiddenService.getHiddenPeerIds(5L)).thenReturn(Set.of());

    PrivateMessage privateMessage = new PrivateMessage();
    privateMessage.setSenderId(9L);
    privateMessage.setReceiverId(5L);
    privateMessage.setContent("你的 AI 写作模型跑通了吗？");
    privateMessage.setCreateTime(LocalDateTime.of(2026, 4, 20, 14, 30));
    when(privateMessageMapper.selectList(any())).thenReturn(List.of(privateMessage));
    when(privateMessageMapper.selectCount(any())).thenReturn(2L);

    User peer = new User();
    peer.setNickname("苏小小");
    peer.setAvatar("https://example.com/avatar.png");
    when(userMapper.selectById(9L)).thenReturn(peer);

    GroupMember groupMember = new GroupMember();
    groupMember.setGroupId(66L);
    groupMember.setUserId(5L);
    groupMember.setLastReadMessageId(120L);
    when(groupMemberMapper.selectList(any())).thenReturn(List.of(groupMember));
    when(groupMemberMapper.selectCount(any())).thenReturn(328L);

    GroupChat groupChat = new GroupChat();
    groupChat.setId(66L);
    groupChat.setName("Python AI 进阶营");
    groupChat.setOwnerId(5L);
    groupChat.setCreateTime(LocalDateTime.of(2026, 4, 18, 9, 0));
    when(groupChatMapper.selectList(any())).thenReturn(List.of(groupChat));

    GroupMessage groupMessage = new GroupMessage();
    groupMessage.setGroupId(66L);
    groupMessage.setId(128L);
    groupMessage.setContent("同学们，今晚记得查收直播课资料。");
    groupMessage.setCreateTime(LocalDateTime.of(2026, 4, 20, 14, 32));
    when(groupMessageMapper.selectOne(any())).thenReturn(groupMessage);
    when(groupMessageMapper.selectCount(any())).thenReturn(7L);

    Map<String, Object> result = controller.overview(authentication);

    assertInstanceOf(List.class, result.get("conversations"));
    assertInstanceOf(List.class, result.get("groups"));

    @SuppressWarnings("unchecked")
    List<Map<String, Object>> conversations = (List<Map<String, Object>>) result.get("conversations");
    @SuppressWarnings("unchecked")
    List<Map<String, Object>> groups = (List<Map<String, Object>>) result.get("groups");

    assertEquals(1, conversations.size());
    assertEquals("苏小小", conversations.get(0).get("nickname"));
    assertEquals(2L, conversations.get(0).get("unreadCount"));

    assertEquals(1, groups.size());
    assertEquals("Python AI 进阶营", groups.get(0).get("name"));
    assertEquals(328L, groups.get(0).get("memberCount"));
    assertEquals(7L, groups.get(0).get("unreadCount"));
  }

  @Test
  void joinedGroupsSkipsAndCleansUpZeroMemberGroups() {
    Authentication authentication = new UsernamePasswordAuthenticationToken("5", null);

    GroupMember groupMember = new GroupMember();
    groupMember.setGroupId(66L);
    groupMember.setUserId(5L);
    when(groupMemberMapper.selectList(any())).thenReturn(List.of(groupMember));

    GroupChat groupChat = new GroupChat();
    groupChat.setId(66L);
    groupChat.setName("空群测试");
    groupChat.setOwnerId(5L);
    groupChat.setCreateTime(LocalDateTime.of(2026, 4, 24, 9, 0));
    when(groupChatMapper.selectList(any())).thenReturn(List.of(groupChat));
    when(groupMemberMapper.selectCount(any())).thenReturn(0L);

    List<Map<String, Object>> result = controller.joinedGroups(authentication);

    assertFalse(result.stream().anyMatch(item -> Long.valueOf(66L).equals(item.get("id"))));
    verify(groupMemberMapper).delete(any());
    verify(groupMessageMapper).delete(any());
    verify(studyGroupProfileMapper).delete(any());
    verify(groupChatMapper).deleteById(66L);
  }

  @Test
  void leaveGroupRejectsOwnerWithHelpfulMessage() {
    Authentication authentication = new UsernamePasswordAuthenticationToken("5", null);

    GroupChat groupChat = new GroupChat();
    groupChat.setId(66L);
    groupChat.setName("Python AI 进阶营");
    groupChat.setOwnerId(5L);
    when(groupChatMapper.selectById(66L)).thenReturn(groupChat);

    IllegalArgumentException error = assertThrows(
        IllegalArgumentException.class,
        () -> controller.leaveGroup(authentication, 66L)
    );

    assertEquals("群主不能直接退群，请先解散群组", error.getMessage());
  }

  @Test
  void markGroupAsReadUpdatesLastReadMessageId() {
    Authentication authentication = new UsernamePasswordAuthenticationToken("5", null);

    GroupMember groupMember = new GroupMember();
    groupMember.setId(18L);
    groupMember.setGroupId(66L);
    groupMember.setUserId(5L);
    groupMember.setLastReadMessageId(120L);
    when(groupMemberMapper.selectOne(any())).thenReturn(groupMember);

    GroupMessage latestMessage = new GroupMessage();
    latestMessage.setId(138L);
    latestMessage.setGroupId(66L);
    latestMessage.setSenderId(9L);
    latestMessage.setContent("新的作业已经发群里了。");
    latestMessage.setCreateTime(LocalDateTime.of(2026, 4, 20, 16, 10));
    when(groupMessageMapper.selectOne(any())).thenReturn(latestMessage);
    when(groupMemberMapper.updateById(any())).thenReturn(1);

    assertEquals(true, controller.markGroupAsRead(66L, authentication));
    assertEquals(138L, groupMember.getLastReadMessageId());
  }

  @Test
  void privateSendRejectsWhenSenderHasBlockedPeer() {
    Authentication authentication = new UsernamePasswordAuthenticationToken("5", null);

    when(userBlockMapper.selectCount(any())).thenReturn(0L, 1L);

    IllegalArgumentException error = assertThrows(
        IllegalArgumentException.class,
        () -> controller.privateSend(authentication, Map.of(
            "peerId", 9L,
            "content", "这条消息不应该发送成功",
            "messageType", "text"
        ))
    );

    assertEquals("当前私聊已被拉黑，暂时无法发送消息", error.getMessage());
  }

  @Test
  void privateChatNotifiesSenderWhenBlockedRelationshipExists() {
    when(userBlockMapper.selectCount(any())).thenReturn(0L, 1L);

    controller.privateChat(9L, Map.of(
        "content", "这条消息不应该发送成功",
        "messageType", "text"
    ), () -> "5");

    verify(messagingTemplate).convertAndSendToUser(eq("5"), eq("/queue/errors"), any());
  }
}
