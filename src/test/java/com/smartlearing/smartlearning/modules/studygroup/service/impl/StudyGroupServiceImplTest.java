package com.smartlearing.smartlearning.modules.studygroup.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartlearing.smartlearning.modules.messaging.dao.GroupChatMapper;
import com.smartlearing.smartlearning.modules.messaging.dao.GroupMemberMapper;
import com.smartlearing.smartlearning.modules.messaging.dao.GroupMessageMapper;
import com.smartlearing.smartlearning.modules.messaging.entity.GroupChat;
import com.smartlearing.smartlearning.modules.user.entity.User;
import com.smartlearing.smartlearning.modules.notification.service.NotificationService;
import com.smartlearing.smartlearning.modules.studygroup.dao.StudyGroupProfileMapper;
import com.smartlearing.smartlearning.modules.user.dao.UserMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class StudyGroupServiceImplTest {

  private static class TestStudyGroupServiceImpl extends StudyGroupServiceImpl {

    TestStudyGroupServiceImpl(
        ObjectMapper objectMapper,
        GroupChatMapper groupChatMapper,
        GroupMemberMapper groupMemberMapper,
        GroupMessageMapper groupMessageMapper,
        UserMapper userMapper,
        NotificationService notificationService
    ) {
      super(objectMapper, groupChatMapper, groupMemberMapper, groupMessageMapper, userMapper, notificationService);
    }

    void injectBaseMapper(StudyGroupProfileMapper mapper) {
      this.baseMapper = mapper;
    }
  }

  private GroupChatMapper groupChatMapper;
  private GroupMemberMapper groupMemberMapper;
  private GroupMessageMapper groupMessageMapper;
  private UserMapper userMapper;
  private NotificationService notificationService;
  private TestStudyGroupServiceImpl service;

  @BeforeEach
  void setUp() {
    groupChatMapper = mock(GroupChatMapper.class);
    groupMemberMapper = mock(GroupMemberMapper.class);
    groupMessageMapper = mock(GroupMessageMapper.class);
    userMapper = mock(UserMapper.class);
    notificationService = mock(NotificationService.class);

    service = new TestStudyGroupServiceImpl(
        new ObjectMapper(),
        groupChatMapper,
        groupMemberMapper,
        groupMessageMapper,
        userMapper,
        notificationService
    );
    service.injectBaseMapper(mock(StudyGroupProfileMapper.class));
  }

  @Test
  void listPublicGroupsSkipsAndCleansZeroMemberGroups() {
    GroupChat emptyGroup = new GroupChat();
    emptyGroup.setId(66L);
    emptyGroup.setName("空群测试");
    emptyGroup.setOwnerId(5L);
    emptyGroup.setCreateTime(LocalDateTime.of(2026, 4, 24, 10, 0));
    when(groupChatMapper.selectList(any())).thenReturn(List.of(emptyGroup));
    when(groupMemberMapper.selectCount(any())).thenReturn(0L);

    List<Map<String, Object>> result = service.listPublicGroups(5L);

    assertEquals(0, result.size());
    verify(groupMemberMapper).delete(any());
    verify(groupMessageMapper).delete(any());
    verify(groupChatMapper).deleteById(66L);
  }

  @Test
  void getGroupDetailTreatsZeroMemberGroupAsMissing() {
    GroupChat emptyGroup = new GroupChat();
    emptyGroup.setId(66L);
    emptyGroup.setName("空群测试");
    emptyGroup.setOwnerId(5L);
    emptyGroup.setCreateTime(LocalDateTime.of(2026, 4, 24, 10, 0));
    when(groupChatMapper.selectById(66L)).thenReturn(emptyGroup);
    when(groupMemberMapper.selectCount(any())).thenReturn(0L);

    IllegalArgumentException error = assertThrows(
        IllegalArgumentException.class,
        () -> service.getGroupDetail(5L, 66L)
    );

    assertEquals("学习小组不存在", error.getMessage());
    verify(groupMemberMapper).delete(any());
    verify(groupMessageMapper).delete(any());
    verify(groupChatMapper).deleteById(66L);
  }

  @Test
  void removeMemberByOwnerDeletesMemberAndSendsSystemNotice() {
    GroupChat group = new GroupChat();
    group.setId(66L);
    group.setName("Python AI 进阶营");
    group.setOwnerId(5L);
    com.smartlearing.smartlearning.modules.messaging.entity.GroupMember member = new com.smartlearing.smartlearning.modules.messaging.entity.GroupMember();
    member.setGroupId(66L);
    member.setUserId(8L);

    when(groupChatMapper.selectById(66L)).thenReturn(group);
    when(groupMemberMapper.selectOne(any())).thenReturn(member);
    when(groupMemberMapper.selectCount(any())).thenReturn(12L, 11L);
    when(groupMemberMapper.delete(any())).thenReturn(1);

    Map<String, Object> result = service.removeMember(5L, 66L, 8L);

    assertEquals(66L, result.get("groupId"));
    assertEquals(8L, result.get("removedUserId"));
    assertEquals(11L, result.get("memberCount"));
    verify(notificationService).notifyStudyGroupMemberRemoved(5L, 8L, 66L, "Python AI 进阶营");
  }

  @Test
  void removeMemberRejectsNonOwner() {
    GroupChat group = new GroupChat();
    group.setId(66L);
    group.setOwnerId(5L);
    when(groupChatMapper.selectById(66L)).thenReturn(group);

    IllegalArgumentException error = assertThrows(
        IllegalArgumentException.class,
        () -> service.removeMember(9L, 66L, 8L)
    );

    assertEquals("仅群主可移出成员", error.getMessage());
  }

  @Test
  void removeMemberRejectsOwnerRemovingSelf() {
    GroupChat group = new GroupChat();
    group.setId(66L);
    group.setOwnerId(5L);
    when(groupChatMapper.selectById(66L)).thenReturn(group);

    IllegalArgumentException error = assertThrows(
        IllegalArgumentException.class,
        () -> service.removeMember(5L, 66L, 5L)
    );

    assertEquals("群主不能移出自己，请使用解散群组", error.getMessage());
  }

  @Test
  void inviteMemberByOwnerAddsMemberAndSendsSystemNotice() {
    GroupChat group = new GroupChat();
    group.setId(66L);
    group.setName("Python AI 进阶营");
    group.setOwnerId(5L);

    User invitedUser = new User();
    invitedUser.setId(18L);
    invitedUser.setUsername("python_fan");
    invitedUser.setNickname("小林");

    when(groupChatMapper.selectById(66L)).thenReturn(group);
    when(userMapper.selectById(18L)).thenReturn(invitedUser);
    when(groupMemberMapper.selectCount(any())).thenReturn(0L, 12L);
    when(groupMemberMapper.insert(any())).thenReturn(1);

    Map<String, Object> result = service.inviteMember(5L, 66L, 18L);

    assertEquals(66L, result.get("groupId"));
    assertEquals(18L, result.get("invitedUserId"));
    assertEquals(12L, result.get("memberCount"));
    verify(notificationService).notifyStudyGroupMemberInvited(5L, 18L, 66L, "Python AI 进阶营");
  }

  @Test
  void inviteMemberRejectsAlreadyJoinedUser() {
    GroupChat group = new GroupChat();
    group.setId(66L);
    group.setOwnerId(5L);

    User invitedUser = new User();
    invitedUser.setId(18L);

    when(groupChatMapper.selectById(66L)).thenReturn(group);
    when(userMapper.selectById(18L)).thenReturn(invitedUser);
    when(groupMemberMapper.selectCount(any())).thenReturn(1L);

    IllegalArgumentException error = assertThrows(
        IllegalArgumentException.class,
        () -> service.inviteMember(5L, 66L, 18L)
    );

    assertEquals("该用户已在学习小组中", error.getMessage());
  }
}
