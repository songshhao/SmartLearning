package com.smartlearing.smartlearning.modules.studygroup.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartlearing.smartlearning.modules.messaging.dao.GroupChatMapper;
import com.smartlearing.smartlearning.modules.messaging.dao.GroupMemberMapper;
import com.smartlearing.smartlearning.modules.messaging.dao.GroupMessageMapper;
import com.smartlearing.smartlearning.modules.messaging.entity.GroupChat;
import com.smartlearing.smartlearning.modules.messaging.entity.GroupMember;
import com.smartlearing.smartlearning.modules.messaging.entity.GroupMessage;
import com.smartlearing.smartlearning.modules.notification.service.NotificationService;
import com.smartlearing.smartlearning.modules.studygroup.dao.StudyGroupProfileMapper;
import com.smartlearing.smartlearning.modules.studygroup.entity.StudyGroupProfile;
import com.smartlearing.smartlearning.modules.studygroup.service.StudyGroupService;
import com.smartlearing.smartlearning.modules.user.dao.UserMapper;
import com.smartlearing.smartlearning.modules.user.entity.User;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class StudyGroupServiceImpl extends ServiceImpl<StudyGroupProfileMapper, StudyGroupProfile> implements StudyGroupService {

  private final ObjectMapper objectMapper;
  private final GroupChatMapper groupChatMapper;
  private final GroupMemberMapper groupMemberMapper;
  private final GroupMessageMapper groupMessageMapper;
  private final UserMapper userMapper;
  private final NotificationService notificationService;

  public StudyGroupServiceImpl(ObjectMapper objectMapper,
      GroupChatMapper groupChatMapper,
      GroupMemberMapper groupMemberMapper,
      GroupMessageMapper groupMessageMapper,
      UserMapper userMapper,
      NotificationService notificationService) {
    this.objectMapper = objectMapper;
    this.groupChatMapper = groupChatMapper;
    this.groupMemberMapper = groupMemberMapper;
    this.groupMessageMapper = groupMessageMapper;
    this.userMapper = userMapper;
    this.notificationService = notificationService;
  }

  @Override
  public List<Map<String, Object>> listPublicGroups(Long userId) {
    QueryWrapper<GroupChat> groupQuery = new QueryWrapper<>();
    groupQuery.orderByDesc("create_time").orderByDesc("id").last("LIMIT 24");
    List<GroupChat> groups = groupChatMapper.selectList(groupQuery);
    if (groups == null || groups.isEmpty()) {
      return Collections.emptyList();
    }

    Map<Long, StudyGroupProfile> profileMap = buildProfileMap(groups.stream().map(GroupChat::getId).collect(Collectors.toList()));
    Set<Long> joinedGroupIds = getJoinedGroupIds(userId);

    List<Map<String, Object>> result = new ArrayList<>();
    for (GroupChat group : groups) {
      Map<String, Object> card = buildGroupCard(group, profileMap.get(group.getId()), joinedGroupIds.contains(group.getId()));
      if (card != null) {
        result.add(card);
      }
    }
    return result;
  }

  @Override
  public Map<String, Object> getGroupDetail(Long userId, Long groupId) {
    GroupChat group = requireGroup(groupId);
    StudyGroupProfile profile = findProfile(groupId);
    List<String> tags = readTags(profile == null ? null : profile.getTagsJson());
    long memberCount = countMembers(groupId);
    if (memberCount <= 0) {
      deleteGroupAggregate(groupId);
      throw new IllegalArgumentException("学习小组不存在");
    }
    boolean joined = isJoined(userId, groupId);
    List<Map<String, Object>> memberHighlights = loadMemberHighlights(groupId);
    GroupMessage lastMessage = getLastMessage(groupId);
    LocalDateTime referenceTime = lastMessage != null && lastMessage.getCreateTime() != null
        ? lastMessage.getCreateTime()
        : group.getCreateTime();

    LinkedHashMap<String, Object> payload = new LinkedHashMap<>();
    payload.put("groupId", group.getId());
    payload.put("id", group.getId());
    payload.put("ownerId", group.getOwnerId());
    payload.put("isOwner", userId != null && userId > 0 && userId.equals(group.getOwnerId()));
    payload.put("name", group.getName());
    payload.put("summary", resolveSummary(group, profile));
    payload.put("notice", resolveNotice(group, profile));
    payload.put("category", resolveCategory(profile));
    payload.put("coverUrl", profile == null ? null : profile.getCoverUrl());
    payload.put("status", resolveStatus(profile));
    payload.put("tags", tags);
    payload.put("memberCount", memberCount);
    payload.put("memberCountLabel", memberCount + " 位成员");
    payload.put("onlineCount", resolveOnlineCount(memberCount));
    payload.put("onlineCountLabel", resolveOnlineCount(memberCount) + " 位成员在线");
    payload.put("joined", joined);
    payload.put("actionLabel", joined ? "进入讨论" : "立即加入");
    payload.put("memberHighlights", memberHighlights);
    payload.put("lastActiveTime", referenceTime);
    payload.put("lastActiveTimeLabel", formatRelativeTime(referenceTime));
    return payload;
  }

  @Override
  @Transactional
  public Map<String, Object> joinGroup(Long userId, Long groupId) {
    requireGroup(groupId);
    if (countMembers(groupId) <= 0) {
      deleteGroupAggregate(groupId);
      throw new IllegalArgumentException("学习小组不存在");
    }
    if (!isJoined(userId, groupId)) {
      GroupMember groupMember = new GroupMember();
      groupMember.setGroupId(groupId);
      groupMember.setUserId(userId);
      groupMember.setCreateTime(LocalDateTime.now());
      groupMemberMapper.insert(groupMember);
    }

    long memberCount = countMembers(groupId);
    LinkedHashMap<String, Object> payload = new LinkedHashMap<>();
    payload.put("groupId", groupId);
    payload.put("joined", true);
    payload.put("memberCount", memberCount);
    payload.put("memberCountLabel", memberCount + " 位成员");
    payload.put("actionLabel", "进入讨论");
    return payload;
  }

  @Override
  @Transactional
  public Map<String, Object> removeMember(Long operatorUserId, Long groupId, Long removedUserId) {
    GroupChat group = requireGroup(groupId);
    if (operatorUserId == null || !operatorUserId.equals(group.getOwnerId())) {
      throw new IllegalArgumentException("仅群主可移出成员");
    }
    if (removedUserId == null || removedUserId <= 0) {
      throw new IllegalArgumentException("要移出的成员不存在");
    }
    if (removedUserId.equals(group.getOwnerId())) {
      throw new IllegalArgumentException("群主不能移出自己，请使用解散群组");
    }

    QueryWrapper<GroupMember> memberQuery = new QueryWrapper<>();
    memberQuery.eq("group_id", groupId).eq("user_id", removedUserId);
    GroupMember member = groupMemberMapper.selectOne(memberQuery);
    if (member == null) {
      throw new IllegalArgumentException("该成员已不在小组内");
    }

    groupMemberMapper.delete(memberQuery);
    cleanupGroupIfEmpty(groupId);

    long memberCount = countMembers(groupId);
    notificationService.notifyStudyGroupMemberRemoved(operatorUserId, removedUserId, groupId, group.getName());

    LinkedHashMap<String, Object> payload = new LinkedHashMap<>();
    payload.put("groupId", groupId);
    payload.put("removedUserId", removedUserId);
    payload.put("memberCount", memberCount);
    payload.put("memberCountLabel", memberCount + " 位成员");
    return payload;
  }

  @Override
  @Transactional
  public Map<String, Object> inviteMember(Long operatorUserId, Long groupId, Long invitedUserId) {
    GroupChat group = requireGroup(groupId);
    if (operatorUserId == null || !operatorUserId.equals(group.getOwnerId())) {
      throw new IllegalArgumentException("仅群主可邀请成员");
    }
    if (invitedUserId == null || invitedUserId <= 0) {
      throw new IllegalArgumentException("要邀请的用户不存在");
    }

    User invitedUser = userMapper.selectById(invitedUserId);
    if (invitedUser == null) {
      throw new IllegalArgumentException("要邀请的用户不存在");
    }
    if (isJoined(invitedUserId, groupId)) {
      throw new IllegalArgumentException("该用户已在学习小组中");
    }

    GroupMember groupMember = new GroupMember();
    groupMember.setGroupId(groupId);
    groupMember.setUserId(invitedUserId);
    groupMember.setCreateTime(LocalDateTime.now());
    groupMemberMapper.insert(groupMember);

    long memberCount = countMembers(groupId);
    notificationService.notifyStudyGroupMemberInvited(operatorUserId, invitedUserId, groupId, group.getName());

    LinkedHashMap<String, Object> payload = new LinkedHashMap<>();
    payload.put("groupId", groupId);
    payload.put("invitedUserId", invitedUserId);
    payload.put("memberCount", memberCount);
    payload.put("memberCountLabel", memberCount + " 位成员");
    payload.put("member", buildMemberPayload(invitedUserId, group.getOwnerId()));
    return payload;
  }

  private Map<Long, StudyGroupProfile> buildProfileMap(List<Long> groupIds) {
    if (groupIds == null || groupIds.isEmpty()) {
      return Collections.emptyMap();
    }
    QueryWrapper<StudyGroupProfile> queryWrapper = new QueryWrapper<>();
    queryWrapper.in("group_id", groupIds);
    List<StudyGroupProfile> profiles = list(queryWrapper);
    if (profiles == null || profiles.isEmpty()) {
      return Collections.emptyMap();
    }

    Map<Long, StudyGroupProfile> profileMap = new HashMap<>();
    for (StudyGroupProfile profile : profiles) {
      if (profile.getGroupId() != null) {
        profileMap.put(profile.getGroupId(), profile);
      }
    }
    return profileMap;
  }

  private StudyGroupProfile findProfile(Long groupId) {
    QueryWrapper<StudyGroupProfile> queryWrapper = new QueryWrapper<>();
    queryWrapper.eq("group_id", groupId).last("LIMIT 1");
    return getOne(queryWrapper, false);
  }

  private Set<Long> getJoinedGroupIds(Long userId) {
    if (userId == null || userId <= 0) {
      return Collections.emptySet();
    }
    QueryWrapper<GroupMember> memberQuery = new QueryWrapper<>();
    memberQuery.eq("user_id", userId);
    List<GroupMember> members = groupMemberMapper.selectList(memberQuery);
    if (members == null || members.isEmpty()) {
      return Collections.emptySet();
    }
    Set<Long> result = new HashSet<>();
    for (GroupMember member : members) {
      if (member.getGroupId() != null) {
        result.add(member.getGroupId());
      }
    }
    return result;
  }

  private boolean isJoined(Long userId, Long groupId) {
    if (userId == null || userId <= 0 || groupId == null || groupId <= 0) {
      return false;
    }
    QueryWrapper<GroupMember> memberQuery = new QueryWrapper<>();
    memberQuery.eq("group_id", groupId).eq("user_id", userId);
    Long count = groupMemberMapper.selectCount(memberQuery);
    return count != null && count > 0;
  }

  private GroupChat requireGroup(Long groupId) {
    if (groupId == null || groupId <= 0) {
      throw new IllegalArgumentException("学习小组不存在");
    }
    GroupChat group = groupChatMapper.selectById(groupId);
    if (group == null) {
      throw new IllegalArgumentException("学习小组不存在");
    }
    return group;
  }

  private Map<String, Object> buildGroupCard(GroupChat group, StudyGroupProfile profile, boolean joined) {
    GroupMessage lastMessage = getLastMessage(group.getId());
    long memberCount = countMembers(group.getId());
    if (memberCount <= 0) {
      deleteGroupAggregate(group.getId());
      return null;
    }
    List<String> tags = readTags(profile == null ? null : profile.getTagsJson());
    LocalDateTime lastTime = lastMessage != null && lastMessage.getCreateTime() != null ? lastMessage.getCreateTime() : group.getCreateTime();

    LinkedHashMap<String, Object> payload = new LinkedHashMap<>();
    payload.put("groupId", group.getId());
    payload.put("id", group.getId());
    payload.put("name", group.getName());
    payload.put("summary", resolveSummary(group, profile));
    payload.put("notice", resolveNotice(group, profile));
    payload.put("category", resolveCategory(profile));
    payload.put("coverUrl", profile == null ? null : profile.getCoverUrl());
    payload.put("status", resolveStatus(profile));
    payload.put("tags", tags);
    payload.put("memberCount", memberCount);
    payload.put("memberCountLabel", memberCount + " 位成员");
    payload.put("joined", joined);
    payload.put("actionLabel", joined ? "进入讨论" : "立即加入");
    payload.put("lastMessage", lastMessage == null || !StringUtils.hasText(lastMessage.getContent()) ? "欢迎进入新的学习小组讨论。" : lastMessage.getContent().trim());
    payload.put("lastMessageTime", lastTime);
    payload.put("lastMessageTimeLabel", formatRelativeTime(lastTime));
    payload.put("accent", joined ? "blue" : "slate");
    payload.put("ownerId", group.getOwnerId());
    return payload;
  }

  private void deleteGroupAggregate(Long groupId) {
    if (groupId == null || groupId <= 0) {
      return;
    }

    QueryWrapper<GroupMember> memberQuery = new QueryWrapper<>();
    memberQuery.eq("group_id", groupId);
    groupMemberMapper.delete(memberQuery);

    QueryWrapper<GroupMessage> messageQuery = new QueryWrapper<>();
    messageQuery.eq("group_id", groupId);
    groupMessageMapper.delete(messageQuery);

    QueryWrapper<StudyGroupProfile> profileQuery = new QueryWrapper<>();
    profileQuery.eq("group_id", groupId);
    remove(profileQuery);

    try {
      groupChatMapper.deleteById(groupId);
    } catch (Exception ignored) {
    }
  }

  private void cleanupGroupIfEmpty(Long groupId) {
    if (countMembers(groupId) <= 0) {
      deleteGroupAggregate(groupId);
    }
  }

  private long countMembers(Long groupId) {
    QueryWrapper<GroupMember> queryWrapper = new QueryWrapper<>();
    queryWrapper.eq("group_id", groupId);
    Long count = groupMemberMapper.selectCount(queryWrapper);
    return count == null ? 0 : count;
  }

  private GroupMessage getLastMessage(Long groupId) {
    QueryWrapper<GroupMessage> queryWrapper = new QueryWrapper<>();
    queryWrapper.eq("group_id", groupId).orderByDesc("id").last("LIMIT 1");
    return groupMessageMapper.selectOne(queryWrapper);
  }

  private List<Map<String, Object>> loadMemberHighlights(Long groupId) {
    QueryWrapper<GroupMember> queryWrapper = new QueryWrapper<>();
    queryWrapper.eq("group_id", groupId).orderByAsc("id").last("LIMIT 8");
    List<GroupMember> members = groupMemberMapper.selectList(queryWrapper);
    if (members == null || members.isEmpty()) {
      return Collections.emptyList();
    }

    GroupChat group = groupChatMapper.selectById(groupId);
    Long ownerId = group == null ? null : group.getOwnerId();
    List<Map<String, Object>> result = new ArrayList<>();
    for (GroupMember member : members) {
      result.add(buildMemberPayload(member.getUserId(), ownerId));
    }

    return result;
  }

  private Map<String, Object> buildMemberPayload(Long memberUserId, Long ownerId) {
    LinkedHashMap<String, Object> payload = new LinkedHashMap<>();
    payload.put("userId", memberUserId);

    User user = userMapper.selectById(memberUserId);
    payload.put("nickname", user != null && StringUtils.hasText(user.getNickname()) ? user.getNickname() : "学习伙伴");
    payload.put("username", user != null && StringUtils.hasText(user.getUsername()) ? user.getUsername() : "");
    payload.put("avatar", user == null ? null : user.getAvatar());
    payload.put("role", ownerId != null && ownerId.equals(memberUserId) ? "群主" : "学习伙伴");
    return payload;
  }

  private List<String> readTags(String rawJson) {
    if (!StringUtils.hasText(rawJson)) {
      return Collections.emptyList();
    }
    try {
      return objectMapper.readValue(rawJson, new TypeReference<List<String>>() {
      });
    } catch (Exception ignored) {
      return Collections.emptyList();
    }
  }

  private String resolveSummary(GroupChat group, StudyGroupProfile profile) {
    if (profile != null && StringUtils.hasText(profile.getSummary())) {
      return profile.getSummary().trim();
    }
    return "围绕「" + group.getName() + "」进行课程共学、资料分享与实战答疑。";
  }

  private String resolveNotice(GroupChat group, StudyGroupProfile profile) {
    if (profile != null && StringUtils.hasText(profile.getNotice())) {
      return profile.getNotice().trim();
    }
    return "欢迎加入「" + group.getName() + "」，建议先阅读群公告并完成首次自我介绍。";
  }

  private String resolveCategory(StudyGroupProfile profile) {
    if (profile != null && StringUtils.hasText(profile.getCategory())) {
      return profile.getCategory().trim();
    }
    return "学习共创";
  }

  private String resolveStatus(StudyGroupProfile profile) {
    if (profile != null && StringUtils.hasText(profile.getStatus())) {
      return profile.getStatus().trim();
    }
    return "open";
  }

  private long resolveOnlineCount(long memberCount) {
    if (memberCount <= 0) {
      return 0;
    }
    long value = Math.max(3, Math.round(memberCount * 0.28));
    return Math.min(memberCount, value);
  }

  private String formatRelativeTime(LocalDateTime time) {
    if (time == null) {
      return "刚刚";
    }
    Duration duration = Duration.between(time, LocalDateTime.now());
    long minutes = Math.max(1, duration.toMinutes());
    if (minutes < 60) {
      return minutes + " 分钟前";
    }
    long hours = duration.toHours();
    if (hours < 24) {
      return hours + " 小时前";
    }
    long days = duration.toDays();
    return days + " 天前";
  }
}
