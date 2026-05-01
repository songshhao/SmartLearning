package com.smartlearing.smartlearning.modules.messaging.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.smartlearing.smartlearning.modules.messaging.entity.GroupMessage;
import com.smartlearing.smartlearning.modules.messaging.entity.GroupChat;
import com.smartlearing.smartlearning.modules.messaging.entity.GroupMember;
import com.smartlearing.smartlearning.modules.messaging.entity.PrivateMessage;
import com.smartlearing.smartlearning.modules.messaging.dao.GroupMessageMapper;
import com.smartlearing.smartlearning.modules.messaging.dao.GroupChatMapper;
import com.smartlearing.smartlearning.modules.messaging.dao.GroupMemberMapper;
import com.smartlearing.smartlearning.modules.messaging.dao.PrivateMessageMapper;
import com.smartlearing.smartlearning.modules.studygroup.dao.StudyGroupProfileMapper;
import com.smartlearing.smartlearning.modules.studygroup.entity.StudyGroupProfile;
import com.smartlearing.smartlearning.modules.user.dao.UserMapper;
import com.smartlearing.smartlearning.modules.user.dao.UserBlockMapper;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import com.smartlearing.smartlearning.modules.messaging.service.PrivateConversationHiddenService;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.security.Principal;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
/**
 * 文件说明：消息模块控制器，负责该模块的接口入口与请求编排。
 */

@Tag(name = "消息/聊天")
@RestController
@RequestMapping("/api/message")
public class MessagingController {

    private final SimpMessagingTemplate messagingTemplate;
    private final GroupMessageMapper groupMessageMapper;
    private final GroupChatMapper groupChatMapper;
    private final GroupMemberMapper groupMemberMapper;
    private final PrivateMessageMapper privateMessageMapper;
    private final StudyGroupProfileMapper studyGroupProfileMapper;
    private final UserMapper userMapper;
    private final UserBlockMapper userBlockMapper;
    private final PrivateConversationHiddenService privateConversationHiddenService;

    public MessagingController(SimpMessagingTemplate messagingTemplate,
            GroupMessageMapper groupMessageMapper,
            PrivateMessageMapper privateMessageMapper,
            GroupChatMapper groupChatMapper,
            GroupMemberMapper groupMemberMapper,
            StudyGroupProfileMapper studyGroupProfileMapper,
            UserMapper userMapper,
            UserBlockMapper userBlockMapper,
            PrivateConversationHiddenService privateConversationHiddenService) {
        this.messagingTemplate = messagingTemplate;
        this.groupMessageMapper = groupMessageMapper;
        this.privateMessageMapper = privateMessageMapper;
        this.groupChatMapper = groupChatMapper;
        this.groupMemberMapper = groupMemberMapper;
        this.studyGroupProfileMapper = studyGroupProfileMapper;
        this.userMapper = userMapper;
        this.userBlockMapper = userBlockMapper;
        this.privateConversationHiddenService = privateConversationHiddenService;
    }

    // 判断指定用户是否已拉黑另一个用户。
    private boolean hasBlocked(Long userId, Long blockedUserId) {
        QueryWrapper<com.smartlearing.smartlearning.modules.user.entity.UserBlock> qw = new QueryWrapper<>();
        qw.eq("user_id", userId).eq("blocked_user_id", blockedUserId);
        Long cnt = userBlockMapper.selectCount(qw);
        return cnt != null && cnt > 0;
    }

    // 判断当前私聊双方之间是否存在任意方向的拉黑关系。
    private boolean hasPrivateBlockRelation(Long userId, Long peerId) {
        return hasBlocked(userId, peerId) || hasBlocked(peerId, userId);
    }

    // 向发送方推送“当前私聊已被拉黑”的错误事件。
    private void notifyPrivateBlocked(Long senderId, Long peerId) {
        Map<String, Object> errorPayload = new HashMap<>();
        errorPayload.put("code", "PRIVATE_CHAT_BLOCKED");
        errorPayload.put("message", "当前私聊已被拉黑，暂时无法发送消息");
        errorPayload.put("peerId", peerId);
        messagingTemplate.convertAndSendToUser(String.valueOf(senderId), "/queue/errors", errorPayload);
    }

    private static final String CHAT_BANNED_CODE = "CHAT_BANNED";
    private static final String CHAT_BANNED_MESSAGE = "Your account is banned from sending messages.";

    // 判断当前用户是否处于禁言或封禁状态。
    private boolean isUserBanned(Long userId) {
        if (userId == null || userId <= 0) {
            return false;
        }
        com.smartlearing.smartlearning.modules.user.entity.User current = userMapper.selectById(userId);
        return current != null && current.getStatus() != null && current.getStatus() == 0;
    }

    // 向被限制聊天的用户推送统一错误提示。
    private void notifyChatBanned(Long userId) {
        if (userId == null || userId <= 0) {
            return;
        }
        Map<String, Object> errorPayload = new HashMap<>();
        errorPayload.put("code", CHAT_BANNED_CODE);
        errorPayload.put("message", CHAT_BANNED_MESSAGE);
        messagingTemplate.convertAndSendToUser(String.valueOf(userId), "/queue/errors", errorPayload);
    }

    // 在消息落库失败时向前端推送错误事件。
    private void notifyMessagePersistFailed(Long userId, String code, String message) {
        if (userId == null || userId <= 0) {
            return;
        }

        Map<String, Object> errorPayload = new HashMap<>();
        errorPayload.put("code", code);
        errorPayload.put("message", message);
        messagingTemplate.convertAndSendToUser(String.valueOf(userId), "/queue/errors", errorPayload);
    }

    // 在发消息前校验用户是否具备发送权限。
    private void ensureUserCanSendMessage(Long userId) {
        if (isUserBanned(userId)) {
            throw new IllegalArgumentException(CHAT_BANNED_MESSAGE);
        }
    }

    // 获取当前用户已隐藏的私聊对象集合。
    private java.util.Set<Long> getHiddenPeerIds(Long userId) {
        return privateConversationHiddenService.getHiddenPeerIds(userId);
    }

    // 判断某个私聊会话是否已被当前用户隐藏。
    private boolean isConversationHidden(Long userId, Long peerId) {
        return privateConversationHiddenService.isConversationHidden(userId, peerId);
    }

    // 为当前用户隐藏指定私聊会话。
    private void hideConversationForUser(Long userId, Long peerId) {
        privateConversationHiddenService.hideConversationForUser(userId, peerId);
    }

    // 恢复当前用户已隐藏的私聊会话。
    private void restoreConversationForUser(Long userId, Long peerId) {
        privateConversationHiddenService.restoreConversationForUser(userId, peerId);
    }

    // 查询指定用户在某个群聊里的成员记录。
    private GroupMember findGroupMember(Long groupId, Long userId) {
        if (groupId == null || groupId <= 0 || userId == null || userId <= 0) {
            return null;
        }

        QueryWrapper<GroupMember> qw = new QueryWrapper<>();
        qw.eq("group_id", groupId).eq("user_id", userId).last("LIMIT 1");
        return groupMemberMapper.selectOne(qw);
    }

    // 获取群聊最新一条消息 ID，供未读基线计算使用。
    private long resolveLatestGroupMessageId(Long groupId) {
        if (groupId == null || groupId <= 0) {
            return 0L;
        }

        QueryWrapper<GroupMessage> qw = new QueryWrapper<>();
        qw.eq("group_id", groupId).orderByDesc("id").last("LIMIT 1");
        GroupMessage latestMessage = groupMessageMapper.selectOne(qw);
        return latestMessage != null && latestMessage.getId() != null ? latestMessage.getId() : 0L;
    }

    // 根据群成员的已读基线统计当前群聊未读数。
    private long resolveGroupUnreadCount(Long groupId, Long userId, GroupMember member) {
        if (groupId == null || groupId <= 0 || userId == null || userId <= 0) {
            return 0L;
        }

        long lastReadMessageId = member != null && member.getLastReadMessageId() != null
                ? member.getLastReadMessageId()
                : resolveLatestGroupMessageId(groupId);

        QueryWrapper<GroupMessage> qw = new QueryWrapper<>();
        qw.eq("group_id", groupId).gt("id", lastReadMessageId).ne("sender_id", userId);
        Long unreadCount = groupMessageMapper.selectCount(qw);
        return unreadCount == null ? 0L : unreadCount;
    }

    // 更新群成员已读基线，确保自己发出的群消息不会被再次计入未读。
    private void touchGroupMemberReadState(Long groupId, Long userId, Long messageId) {
        if (groupId == null || groupId <= 0 || userId == null || userId <= 0 || messageId == null || messageId < 0) {
            return;
        }

        GroupMember member = findGroupMember(groupId, userId);
        if (member == null) {
            return;
        }

        Long currentLastReadMessageId = member.getLastReadMessageId();
        if (currentLastReadMessageId != null && currentLastReadMessageId >= messageId) {
            return;
        }

        member.setLastReadMessageId(messageId);
        try {
            groupMemberMapper.updateById(member);
        } catch (Exception ignored) {
        }
    }

    private long countGroupMembers(Long groupId) {
        if (groupId == null || groupId <= 0) {
            return 0L;
        }

        QueryWrapper<GroupMember> queryWrapper = new QueryWrapper<>();
        queryWrapper.eq("group_id", groupId);
        Long count = groupMemberMapper.selectCount(queryWrapper);
        return count == null ? 0L : count;
    }

    private void deleteGroupAggregate(Long groupId) {
        if (groupId == null || groupId <= 0) {
            return;
        }

        QueryWrapper<GroupMember> memberQw = new QueryWrapper<>();
        memberQw.eq("group_id", groupId);
        groupMemberMapper.delete(memberQw);

        QueryWrapper<GroupMessage> messageQw = new QueryWrapper<>();
        messageQw.eq("group_id", groupId);
        groupMessageMapper.delete(messageQw);

        QueryWrapper<StudyGroupProfile> profileQw = new QueryWrapper<>();
        profileQw.eq("group_id", groupId);
        studyGroupProfileMapper.delete(profileQw);

        try {
            groupChatMapper.deleteById(groupId);
        } catch (Exception ignored) {
        }
    }

    private void cleanupGroupIfEmpty(Long groupId) {
        if (countGroupMembers(groupId) <= 0) {
            deleteGroupAggregate(groupId);
        }
    }

    private void notifyGroupInboxMembers(Long groupId, Map<String, Object> out) {
        if (groupId == null || groupId <= 0 || out == null || out.isEmpty()) {
            return;
        }

        QueryWrapper<GroupMember> memberQuery = new QueryWrapper<>();
        memberQuery.eq("group_id", groupId);
        List<GroupMember> members = groupMemberMapper.selectList(memberQuery);
        if (members == null || members.isEmpty()) {
            return;
        }

        for (GroupMember member : members) {
            Long memberUserId = member == null ? null : member.getUserId();
            if (memberUserId == null || memberUserId <= 0) {
                continue;
            }
            messagingTemplate.convertAndSendToUser(String.valueOf(memberUserId), "/queue/inbox", out);
        }
    }

    @Operation(summary = "创建群聊")
    @PreAuthorize("isAuthenticated()")
    @org.springframework.web.bind.annotation.PostMapping("/group")
    // 创建新的群聊，并把创建者自动加入群成员。
    public Map<String, Object> createGroup(Authentication auth,
            @RequestParam String name) {
        Long ownerId = Long.parseLong(auth.getName());
        ensureUserCanSendMessage(ownerId);
        if (name == null || name.isBlank())
            throw new IllegalArgumentException("Group name cannot be empty");
        GroupChat g = new GroupChat();
        g.setName(name.trim());
        g.setOwnerId(ownerId);
        g.setCreateTime(java.time.LocalDateTime.now());
        groupChatMapper.insert(g);
        com.smartlearing.smartlearning.modules.messaging.entity.GroupMember gm = new com.smartlearing.smartlearning.modules.messaging.entity.GroupMember();
        gm.setGroupId(g.getId());
        gm.setUserId(ownerId);
        gm.setLastReadMessageId(0L);
        gm.setCreateTime(java.time.LocalDateTime.now());
        try {
            groupMemberMapper.insert(gm);
        } catch (Exception ignored) {
        }
        Map<String, Object> resp = new HashMap<>();
        resp.put("id", g.getId());
        resp.put("name", g.getName());
        return resp;
    }

    @Operation(summary = "我创建的群聊")
    @PreAuthorize("isAuthenticated()")
    @GetMapping("/group/my")
    // 获取当前用户创建的群聊列表。
    public List<Map<String, Object>> myGroups(Authentication auth) {
        Long me = Long.parseLong(auth.getName());
        QueryWrapper<GroupChat> qw = new QueryWrapper<>();
        qw.eq("owner_id", me).orderByDesc("create_time");
        List<GroupChat> list = groupChatMapper.selectList(qw);
        return list.stream()
                .map(group -> enrichGroupInfo(group, findGroupMember(group.getId(), me), me))
                .filter(java.util.Objects::nonNull)
                .collect(java.util.stream.Collectors.toList());
    }

    @Operation(summary = "我加入的群聊")
    @PreAuthorize("isAuthenticated()")
    @GetMapping("/group/joined")
    // 获取当前用户加入的群聊列表。
    public List<Map<String, Object>> joinedGroups(Authentication auth) {
        Long me = Long.parseLong(auth.getName());
        QueryWrapper<com.smartlearing.smartlearning.modules.messaging.entity.GroupMember> memberQw = new QueryWrapper<>();
        memberQw.eq("user_id", me);
        List<com.smartlearing.smartlearning.modules.messaging.entity.GroupMember> members = groupMemberMapper
                .selectList(memberQw);

        if (members.isEmpty()) {
            return new java.util.ArrayList<>();
        }
        Map<Long, GroupMember> memberMap = new HashMap<>();
        for (GroupMember member : members) {
            if (member.getGroupId() != null) {
                memberMap.put(member.getGroupId(), member);
            }
        }
        List<Long> groupIds = members.stream()
                .map(com.smartlearing.smartlearning.modules.messaging.entity.GroupMember::getGroupId)
                .collect(java.util.stream.Collectors.toList());
        QueryWrapper<GroupChat> groupQw = new QueryWrapper<>();
        groupQw.in("id", groupIds).orderByDesc("create_time");
        List<GroupChat> list = groupChatMapper.selectList(groupQw);
        return list.stream()
                .map(group -> enrichGroupInfo(group, memberMap.get(group.getId()), me))
                .filter(java.util.Objects::nonNull)
                .collect(java.util.stream.Collectors.toList());
    }

    // 为群聊对象补齐成员数、拥有者等展示字段。
    private Map<String, Object> enrichGroupInfo(GroupChat g, GroupMember member, Long viewerId) {
        long memberCount = countGroupMembers(g.getId());
        if (memberCount <= 0) {
            deleteGroupAggregate(g.getId());
            return null;
        }

        Map<String, Object> map = new HashMap<>();
        map.put("id", g.getId());
        map.put("name", g.getName());
        map.put("ownerId", g.getOwnerId());
        map.put("createTime", g.getCreateTime());
        QueryWrapper<GroupMessage> lastMsgQw = new QueryWrapper<>();
        lastMsgQw.eq("group_id", g.getId()).orderByDesc("id").last("LIMIT 1");
        GroupMessage lastMsg = groupMessageMapper.selectOne(lastMsgQw);
        if (lastMsg != null) {
            map.put("lastMessage", lastMsg.getContent());
            map.put("lastMessageTime", lastMsg.getCreateTime());
        } else {
            map.put("lastMessage", "鏆傛棤娑堟伅");
            map.put("lastMessageTime", null);
        }

        map.put("memberCount", memberCount);
        map.put("unreadCount", resolveGroupUnreadCount(g.getId(), viewerId, member));
        return map;
    }

    @Operation(summary = "添加群成员（仅群主）")
    @PreAuthorize("isAuthenticated()")
    @org.springframework.web.bind.annotation.PostMapping("/group/{groupId}/members")
    // 向群聊添加成员，仅群主可操作。
    public boolean addMember(Authentication auth,
            @org.springframework.web.bind.annotation.PathVariable Long groupId,
            @RequestParam Long userId) {
        Long me = Long.parseLong(auth.getName());
        ensureUserCanSendMessage(me);
        GroupChat g = groupChatMapper.selectById(groupId);
        if (g == null) {
            throw new IllegalArgumentException("Group chat does not exist");
        }
        if (!me.equals(g.getOwnerId())) {
            throw new IllegalArgumentException("Only group owner can add members");
        }
        com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<com.smartlearing.smartlearning.modules.messaging.entity.GroupMember> qw = new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<>();
        qw.eq("group_id", groupId).eq("user_id", userId);
        Long cnt = groupMemberMapper.selectCount(qw);
        if (cnt != null && cnt > 0) {
            return true;
        }
        com.smartlearing.smartlearning.modules.messaging.entity.GroupMember gm = new com.smartlearing.smartlearning.modules.messaging.entity.GroupMember();
        gm.setGroupId(groupId);
        gm.setUserId(userId);
        gm.setLastReadMessageId(resolveLatestGroupMessageId(groupId));
        gm.setCreateTime(java.time.LocalDateTime.now());
        try {
            groupMemberMapper.insert(gm);
        } catch (Exception e) {
            throw new RuntimeException("娣诲姞缇ゆ垚鍛樺け璐? " + e.getMessage());
        }
        return true;
    }

    @Operation(summary = "移除群成员（仅群主）")
    @PreAuthorize("isAuthenticated()")
    @org.springframework.web.bind.annotation.DeleteMapping("/group/{groupId}/members/{userId}")
    // 从群聊移除成员，仅群主可操作。
    public boolean removeMember(Authentication auth,
            @org.springframework.web.bind.annotation.PathVariable Long groupId,
            @org.springframework.web.bind.annotation.PathVariable Long userId) {
        Long me = Long.parseLong(auth.getName());
        ensureUserCanSendMessage(me);
        GroupChat g = groupChatMapper.selectById(groupId);
        if (g == null) {
            throw new IllegalArgumentException("Group chat does not exist");
        }
        if (!me.equals(g.getOwnerId())) {
            throw new IllegalArgumentException("浠呯兢涓诲彲绉婚櫎鎴愬憳");
        }
        if (userId != null && userId.equals(g.getOwnerId())) {
            throw new IllegalArgumentException("群主不能直接退群，请先解散群组");
        }
        com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<com.smartlearing.smartlearning.modules.messaging.entity.GroupMember> qw = new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<>();
        qw.eq("group_id", groupId).eq("user_id", userId);
        groupMemberMapper.delete(qw);
        cleanupGroupIfEmpty(groupId);
        return true;
    }

    @Operation(summary = "退出群聊（成员本人）")
    @PreAuthorize("isAuthenticated()")
    @org.springframework.web.bind.annotation.DeleteMapping("/group/{groupId}/leave")
    // 当前用户主动退出群聊。
    public boolean leaveGroup(Authentication auth,
            @org.springframework.web.bind.annotation.PathVariable Long groupId) {
        Long me = Long.parseLong(auth.getName());
        ensureUserCanSendMessage(me);
        GroupChat g = groupChatMapper.selectById(groupId);
        if (g == null) {
            throw new IllegalArgumentException("Group chat does not exist");
        }
        if (me.equals(g.getOwnerId())) {
            throw new IllegalArgumentException("群主不能直接退群，请先解散群组");
        }

        com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<com.smartlearing.smartlearning.modules.messaging.entity.GroupMember> qw = new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<>();
        qw.eq("group_id", groupId).eq("user_id", me);
        groupMemberMapper.delete(qw);
        cleanupGroupIfEmpty(groupId);
        return true;
    }

    @Operation(summary = "解散群聊（仅群主）")
    @PreAuthorize("isAuthenticated()")
    @org.springframework.web.bind.annotation.DeleteMapping("/group/{groupId}/dissolve")
    // 解散当前用户拥有的群聊。
    public boolean dissolveGroup(Authentication auth,
            @org.springframework.web.bind.annotation.PathVariable Long groupId) {
        Long me = Long.parseLong(auth.getName());
        ensureUserCanSendMessage(me);
        GroupChat g = groupChatMapper.selectById(groupId);
        if (g == null) {
            throw new IllegalArgumentException("Group chat does not exist");
        }
        if (!me.equals(g.getOwnerId())) {
            throw new IllegalArgumentException("浠呯兢涓诲彲瑙ｆ暎缇よ亰");
        }
        deleteGroupAggregate(groupId);
        return true;
    }
    @Operation(summary = "群成员列表")
    @PreAuthorize("isAuthenticated()")
    @GetMapping("/group/{groupId}/members")
    // 获取群聊成员列表，供右侧成员面板展示。
    public List<Map<String, Object>> listMembers(Authentication auth,
            @org.springframework.web.bind.annotation.PathVariable Long groupId) {
        com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<com.smartlearing.smartlearning.modules.messaging.entity.GroupMember> qw = new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<>();
        qw.eq("group_id", groupId).orderByAsc("id");
        List<com.smartlearing.smartlearning.modules.messaging.entity.GroupMember> members = groupMemberMapper
                .selectList(qw);

        return members.stream().map(m -> {
            Map<String, Object> map = new HashMap<>();
            map.put("id", m.getId());
            map.put("groupId", m.getGroupId());
            map.put("userId", m.getUserId());
            map.put("createTime", m.getCreateTime());

            com.smartlearing.smartlearning.modules.user.entity.User user = userMapper.selectById(m.getUserId());
            if (user != null) {
                map.put("nickname", user.getNickname());
                map.put("avatar", user.getAvatar());
            } else {
                map.put("nickname", "Unknown user");
                map.put("avatar", null);
            }
            return map;
        }).collect(java.util.stream.Collectors.toList());
    }
    @MessageMapping("/chat/group/{groupId}")
    // 处理群聊实时消息发送、落库和广播。
    public void groupChat(@DestinationVariable Long groupId, @Payload Map<String, Object> body, Principal principal) {
        if (principal == null)
            return;
        Long senderId = Long.parseLong(principal.getName());
        if (isUserBanned(senderId)) {
            notifyChatBanned(senderId);
            return;
        }
        GroupMember currentMember = findGroupMember(groupId, senderId);
        if (currentMember == null)
            return;
        String content = String.valueOf(body.getOrDefault("content", ""));
        String messageType = String.valueOf(body.getOrDefault("messageType", "text"));
        String attachmentUrl = (String) body.get("attachmentUrl");
        String attachmentData = (String) body.get("attachmentData");

        GroupMessage gm = new GroupMessage();
        gm.setGroupId(groupId);
        gm.setSenderId(senderId);
        gm.setContent(content);
        gm.setMessageType(messageType);
        gm.setAttachmentUrl(attachmentUrl);
        gm.setAttachmentData(attachmentData);
        gm.setCreateTime(LocalDateTime.now());
        try {
            int inserted = groupMessageMapper.insert(gm);
            if (inserted <= 0 || gm.getId() == null) {
                throw new IllegalStateException("Failed to persist group message");
            }
        } catch (Exception e) {
            notifyMessagePersistFailed(senderId, "GROUP_MESSAGE_PERSIST_FAILED", "Message persistence failed. Please retry.");
            return;
        }
        touchGroupMemberReadState(groupId, senderId, gm.getId());
        Map<String, Object> out = new HashMap<>();
        out.put("id", gm.getId());
        out.put("groupId", gm.getGroupId());
        out.put("senderId", gm.getSenderId());
        out.put("content", gm.getContent());
        out.put("messageType", gm.getMessageType());
        out.put("attachmentUrl", gm.getAttachmentUrl());
        out.put("attachmentData", gm.getAttachmentData());
        out.put("createTime", gm.getCreateTime());
        com.smartlearing.smartlearning.modules.user.entity.User sender = userMapper.selectById(senderId);
        if (sender != null) {
            out.put("senderNickname", sender.getNickname());
            out.put("senderAvatar", sender.getAvatar());
        }

        messagingTemplate.convertAndSend("/topic/chat/" + groupId, out);
        notifyGroupInboxMembers(groupId, out);
    }
    @MessageMapping("/chat/private/{peerId}")
    // 处理私聊实时消息发送、拉黑校验和回执推送。
    public void privateChat(@DestinationVariable Long peerId, @Payload Map<String, Object> body, Principal principal) {
        if (principal == null)
            return;
        Long senderId = Long.parseLong(principal.getName());
        if (isUserBanned(senderId)) {
            notifyChatBanned(senderId);
            return;
        }
        if (senderId.equals(peerId))
            return;
        if (hasPrivateBlockRelation(senderId, peerId)) {
            notifyPrivateBlocked(senderId, peerId);
            return;
        }
        String content = String.valueOf(body.getOrDefault("content", ""));
        String messageType = String.valueOf(body.getOrDefault("messageType", "text"));
        String attachmentUrl = (String) body.get("attachmentUrl");
        String attachmentData = (String) body.get("attachmentData");

        PrivateMessage pm = new PrivateMessage();
        pm.setSenderId(senderId);
        pm.setReceiverId(peerId);
        pm.setContent(content);
        pm.setMessageType(messageType);
        pm.setAttachmentUrl(attachmentUrl);
        pm.setAttachmentData(attachmentData);
        pm.setIsRead(0);
        pm.setCreateTime(LocalDateTime.now());
        try {
            int inserted = privateMessageMapper.insert(pm);
            if (inserted <= 0 || pm.getId() == null) {
                throw new IllegalStateException("Failed to persist private message");
            }
        } catch (Exception e) {
            notifyMessagePersistFailed(senderId, "PRIVATE_MESSAGE_PERSIST_FAILED", "Message persistence failed. Please retry.");
            return;
        }
        restoreConversationForUser(senderId, peerId);
        restoreConversationForUser(peerId, senderId);
        Map<String, Object> out = new HashMap<>();
        out.put("id", pm.getId());
        out.put("senderId", pm.getSenderId());
        out.put("receiverId", pm.getReceiverId());
        out.put("content", pm.getContent());
        out.put("messageType", pm.getMessageType());
        out.put("attachmentUrl", pm.getAttachmentUrl());
        out.put("attachmentData", pm.getAttachmentData());
        out.put("createTime", pm.getCreateTime());
        com.smartlearing.smartlearning.modules.user.entity.User sender = userMapper.selectById(senderId);
        if (sender != null) {
            out.put("senderNickname", sender.getNickname());
            out.put("senderAvatar", sender.getAvatar());
        }
        messagingTemplate.convertAndSendToUser(String.valueOf(peerId), "/queue/chat/" + senderId, out);
        messagingTemplate.convertAndSendToUser(String.valueOf(senderId), "/queue/chat/" + peerId, out);

        // Also emit to inbox so sidebar conversation previews and unread badges stay updated.
        messagingTemplate.convertAndSendToUser(String.valueOf(peerId), "/queue/inbox", out);
        messagingTemplate.convertAndSendToUser(String.valueOf(senderId), "/queue/inbox", out);
    }

    @Operation(summary = "消息历史")
    @PreAuthorize("isAuthenticated()")
    @GetMapping("/history")
    // 获取群聊或私聊历史消息。
    public List<?> history(Authentication auth,
            @RequestParam(required = false) Long peerId,
            @RequestParam(required = false) Long groupId,
            @RequestParam(required = false) Long beforeId,
            @RequestParam(required = false, defaultValue = "20") Integer limit) {
        int pageSize = (limit == null || limit <= 0 || limit > 100) ? 20 : limit;
        if (groupId != null) {
            Long me = Long.parseLong(auth.getName());
            GroupMember currentMember = findGroupMember(groupId, me);
            if (currentMember == null) {
                return java.util.Collections.emptyList();
            }
            QueryWrapper<GroupMessage> qw = new QueryWrapper<>();
            qw.eq("group_id", groupId);
            if (beforeId != null)
                qw.lt("id", beforeId);
            qw.orderByDesc("id").last("limit " + pageSize);
            List<GroupMessage> list = groupMessageMapper.selectList(qw);
            return list.stream().map(m -> {
                Map<String, Object> map = new HashMap<>();
                map.put("id", m.getId());
                map.put("groupId", m.getGroupId());
                map.put("senderId", m.getSenderId());
                map.put("content", m.getContent());
                map.put("messageType", m.getMessageType());
                map.put("attachmentUrl", m.getAttachmentUrl());
                map.put("attachmentData", m.getAttachmentData());
                map.put("createTime", m.getCreateTime());
                com.smartlearing.smartlearning.modules.user.entity.User sender = userMapper.selectById(m.getSenderId());
                if (sender != null) {
                    map.put("senderNickname", sender.getNickname());
                    map.put("senderAvatar", sender.getAvatar());
                }
                return map;
            }).collect(java.util.stream.Collectors.toList());
        }
        Long me = Long.parseLong(auth.getName());
        if (peerId != null) {
            if (isConversationHidden(me, peerId)) {
                return java.util.Collections.emptyList();
            }
            QueryWrapper<PrivateMessage> qw = new QueryWrapper<>();
            qw.and(w -> w.eq("sender_id", me).eq("receiver_id", peerId))
                    .or(w -> w.eq("sender_id", peerId).eq("receiver_id", me));
            if (beforeId != null)
                qw.lt("id", beforeId);
            qw.orderByDesc("id").last("limit " + pageSize);
            List<PrivateMessage> list = privateMessageMapper.selectList(qw);
            return list.stream().map(m -> {
                Map<String, Object> map = new HashMap<>();
                map.put("id", m.getId());
                map.put("senderId", m.getSenderId());
                map.put("receiverId", m.getReceiverId());
                map.put("content", m.getContent());
                map.put("messageType", m.getMessageType());
                map.put("attachmentUrl", m.getAttachmentUrl());
                map.put("attachmentData", m.getAttachmentData());
                map.put("createTime", m.getCreateTime());
                com.smartlearing.smartlearning.modules.user.entity.User sender = userMapper.selectById(m.getSenderId());
                if (sender != null) {
                    map.put("senderNickname", sender.getNickname());
                    map.put("senderAvatar", sender.getAvatar());
                }
                return map;
            }).collect(java.util.stream.Collectors.toList());
        }
        return java.util.Collections.emptyList();
    }

    @Operation(summary = "调试：通过接口发送私聊消息")
    @PreAuthorize("isAuthenticated()")
    @org.springframework.web.bind.annotation.PostMapping("/private/send")
    // 通过 HTTP 方式发送私聊消息，兼容非 WebSocket 场景。
    public java.util.Map<String, Object> privateSend(Authentication auth,
            @org.springframework.web.bind.annotation.RequestBody java.util.Map<String, Object> body) {
        Long senderId = Long.parseLong(auth.getName());
        ensureUserCanSendMessage(senderId);
        Long peerId = null;
        Object pid = body == null ? null : body.get("peerId");
        if (pid != null) {
            try {
                peerId = Long.parseLong(String.valueOf(pid));
            } catch (NumberFormatException ignored) {
            }
        }
        String content = String.valueOf(body == null ? "" : body.getOrDefault("content", ""));
        String messageType = String.valueOf(body.getOrDefault("messageType", "text"));
        String attachmentUrl = (String) body.get("attachmentUrl");
        String attachmentData = (String) body.get("attachmentData");

        if (peerId == null)
            throw new IllegalArgumentException("鍙傛暟 peerId 涓嶈兘涓虹┖");
        if (senderId.equals(peerId))
            throw new IllegalArgumentException("Cannot send private message to yourself");
        if (hasPrivateBlockRelation(senderId, peerId))
            throw new IllegalArgumentException("当前私聊已被拉黑，暂时无法发送消息");
        if ("text".equals(messageType) || "emoji".equals(messageType) || "article".equals(messageType)) {
            if (content == null || content.isBlank())
                throw new IllegalArgumentException("Content cannot be empty");
        } else if ("image".equals(messageType) || "voice".equals(messageType)) {
            if (attachmentUrl == null || attachmentUrl.isBlank())
                throw new IllegalArgumentException("Attachment URL is required for image/voice messages");
        }

        PrivateMessage pm = new PrivateMessage();
        pm.setSenderId(senderId);
        pm.setReceiverId(peerId);
        pm.setContent(content);
        pm.setMessageType(messageType);
        pm.setAttachmentUrl(attachmentUrl);
        pm.setAttachmentData(attachmentData);
        pm.setIsRead(0);
        pm.setCreateTime(LocalDateTime.now());
        int inserted = privateMessageMapper.insert(pm);
        if (inserted <= 0 || pm.getId() == null) {
            throw new IllegalStateException("Failed to persist private message");
        }
        restoreConversationForUser(senderId, peerId);
        restoreConversationForUser(peerId, senderId);
        com.smartlearing.smartlearning.modules.user.entity.User sender = userMapper.selectById(senderId);

        java.util.Map<String, Object> out = new java.util.HashMap<>();
        out.put("id", pm.getId());
        out.put("senderId", pm.getSenderId());
        out.put("receiverId", pm.getReceiverId());
        out.put("senderNickname", sender != null ? sender.getNickname() : "Unknown user");
        out.put("senderAvatar", sender != null ? sender.getAvatar() : null);
        out.put("content", pm.getContent());
        out.put("messageType", pm.getMessageType());
        out.put("attachmentUrl", pm.getAttachmentUrl());
        out.put("attachmentData", pm.getAttachmentData());
        out.put("createTime", pm.getCreateTime());
        messagingTemplate.convertAndSendToUser(String.valueOf(peerId), "/queue/chat/" + senderId, out);
        messagingTemplate.convertAndSendToUser(String.valueOf(senderId), "/queue/chat/" + peerId, out);

        // Also emit to inbox so sidebar conversation previews and unread badges stay updated.
        messagingTemplate.convertAndSendToUser(String.valueOf(peerId), "/queue/inbox", out);
        messagingTemplate.convertAndSendToUser(String.valueOf(senderId), "/queue/inbox", out);

        return out;
    }

    @Operation(summary = "消息中心概览")
    @PreAuthorize("isAuthenticated()")
    @GetMapping("/overview")
    public Map<String, Object> overview(Authentication auth) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("conversations", getConversations(auth));
        payload.put("groups", joinedGroups(auth));
        return payload;
    }

    @Operation(summary = "获取会话列表")
    @PreAuthorize("isAuthenticated()")
    @org.springframework.web.bind.annotation.GetMapping("/conversations")
    // 获取当前用户的私聊会话列表。
    public java.util.List<java.util.Map<String, Object>> getConversations(Authentication auth) {
        Long userId = Long.parseLong(auth.getName());
        java.util.Set<Long> hiddenPeerIds = getHiddenPeerIds(userId);
        java.util.List<java.util.Map<String, Object>> conversations = new java.util.ArrayList<>();

        try {
            com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<PrivateMessage> qw = new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<>();
            qw.and(w -> w.eq("sender_id", userId).or().eq("receiver_id", userId))
                    .orderByDesc("create_time");

            java.util.List<PrivateMessage> messages = privateMessageMapper.selectList(qw);
            java.util.Set<Long> peerIds = new java.util.HashSet<>();

            if (messages != null) {
                for (PrivateMessage msg : messages) {
                    if (msg.getSenderId() == null || msg.getReceiverId() == null)
                        continue;

                    Long peerId = msg.getSenderId().equals(userId) ? msg.getReceiverId() : msg.getSenderId();
                    if (peerId == null || peerIds.contains(peerId) || hiddenPeerIds.contains(peerId))
                        continue;

                    peerIds.add(peerId);
                    com.smartlearing.smartlearning.modules.user.entity.User peer = userMapper.selectById(peerId);
                    com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<PrivateMessage> unreadQw = new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<>();
                    unreadQw.eq("sender_id", peerId).eq("receiver_id", userId).eq("is_read", 0);
                    long unreadCount = privateMessageMapper.selectCount(unreadQw);

                    java.util.Map<String, Object> conversation = new java.util.HashMap<>();
                    conversation.put("userId", peerId);
                    conversation.put("nickname", peer != null ? peer.getNickname() : "Unknown user");
                    conversation.put("avatar", peer != null ? peer.getAvatar() : null);
                    conversation.put("lastMessage", msg.getContent());
                    conversation.put("lastMessageTime", msg.getCreateTime());
                    conversation.put("unreadCount", unreadCount);
                    conversations.add(conversation);
                }
            }

            return conversations;
        } catch (Exception e) {
            System.err.println("Error in getConversations: " + e.getMessage());
            e.printStackTrace();
            return conversations;
        }
    }

    @Operation(summary = "删除私聊会话")
    @PreAuthorize("isAuthenticated()")
    @org.springframework.web.bind.annotation.DeleteMapping("/conversation/{peerId}")
    // 为当前用户隐藏或删除指定私聊会话。
    public boolean deleteConversation(@org.springframework.web.bind.annotation.PathVariable Long peerId, Authentication auth) {
        Long userId = Long.parseLong(auth.getName());
        if (peerId == null || peerId <= 0 || userId.equals(peerId)) {
            return false;
        }

        try {
            hideConversationForUser(userId, peerId);

            com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper<PrivateMessage> markRead = new com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper<>();
            markRead.eq("sender_id", peerId)
                    .eq("receiver_id", userId)
                    .eq("is_read", 0)
                    .set("is_read", 1);
            privateMessageMapper.update(null, markRead);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    @Operation(summary = "私聊消息标记已读")
    @PreAuthorize("isAuthenticated()")
    @org.springframework.web.bind.annotation.PostMapping("/read/{peerId}")
    // 将与指定对象的私聊消息标记为已读。
    public boolean markAsRead(@org.springframework.web.bind.annotation.PathVariable Long peerId, Authentication auth) {
        Long userId = Long.parseLong(auth.getName());

        try {
            com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper<PrivateMessage> uw = new com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper<>();
            uw.eq("sender_id", peerId)
                    .eq("receiver_id", userId)
                    .eq("is_read", 0)
                    .set("is_read", 1);

            int updatedCount = privateMessageMapper.update(null, uw);
            return updatedCount > 0;
        } catch (Exception e) {
            return false;
        }
    }

    @Operation(summary = "群聊消息标记已读")
    @PreAuthorize("isAuthenticated()")
    @org.springframework.web.bind.annotation.PostMapping("/group/{groupId}/read")
    // 将当前用户在指定群聊中的消息标记为已读。
    public boolean markGroupAsRead(@org.springframework.web.bind.annotation.PathVariable Long groupId, Authentication auth) {
        Long userId = Long.parseLong(auth.getName());

        try {
            GroupMember member = findGroupMember(groupId, userId);
            if (member == null) {
                return false;
            }

            long latestGroupMessageId = resolveLatestGroupMessageId(groupId);
            Long currentLastReadMessageId = member.getLastReadMessageId();
            member.setLastReadMessageId(
                    currentLastReadMessageId != null && currentLastReadMessageId > latestGroupMessageId
                            ? currentLastReadMessageId
                            : latestGroupMessageId
            );
            return groupMemberMapper.updateById(member) > 0;
        } catch (Exception e) {
            return false;
        }
    }

    @Operation(summary = "获取未读消息数量")
    @PreAuthorize("isAuthenticated()")
    @org.springframework.web.bind.annotation.GetMapping("/unread-count")
    // 统计当前用户的未读私聊消息数。
    public java.util.Map<String, Object> getUnreadCount(Authentication auth) {
        Long userId = Long.parseLong(auth.getName());

        try {
            java.util.Set<Long> hiddenPeerIds = getHiddenPeerIds(userId);
            com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<PrivateMessage> qw = new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<>();
            qw.eq("receiver_id", userId).eq("is_read", 0);
            if (!hiddenPeerIds.isEmpty()) {
                qw.notIn("sender_id", hiddenPeerIds);
            }

            long unreadCount = privateMessageMapper.selectCount(qw);

            java.util.Map<String, Object> result = new java.util.HashMap<>();
            result.put("count", unreadCount);
            return result;
        } catch (Exception e) {
            java.util.Map<String, Object> result = new java.util.HashMap<>();
            result.put("count", 0);
            return result;
        }
    }

    @Operation(summary = "获取私聊消息历史")
    @PreAuthorize("isAuthenticated()")
    @org.springframework.web.bind.annotation.GetMapping("/private/history")
    // 获取指定私聊对象的历史消息记录。
    public java.util.List<java.util.Map<String, Object>> getPrivateHistory(Authentication auth,
            @RequestParam Long peerId,
            @RequestParam(defaultValue = "1") Integer current,
            @RequestParam(defaultValue = "20") Integer size) {
        try {
            Long userId = Long.parseLong(auth.getName());
            if (isConversationHidden(userId, peerId)) {
                return new java.util.ArrayList<>();
            }
            com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<PrivateMessage> qw = new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<>();
            qw.and(w -> w.and(x -> x.eq("sender_id", userId).eq("receiver_id", peerId))
                    .or(x -> x.eq("sender_id", peerId).eq("receiver_id", userId)))
                    .orderByDesc("create_time");

            com.baomidou.mybatisplus.extension.plugins.pagination.Page<PrivateMessage> page = new com.baomidou.mybatisplus.extension.plugins.pagination.Page<>(
                    current, size);
            java.util.List<PrivateMessage> records = privateMessageMapper.selectPage(page, qw).getRecords();

            if (records == null)
                return new java.util.ArrayList<>();

            return records.stream().map(m -> {
                java.util.Map<String, Object> map = new java.util.HashMap<>();
                map.put("id", m.getId());
                map.put("senderId", m.getSenderId());
                map.put("receiverId", m.getReceiverId());
                map.put("content", m.getContent());
                map.put("messageType", m.getMessageType());
                map.put("attachmentUrl", m.getAttachmentUrl());
                map.put("attachmentData", m.getAttachmentData());
                map.put("createTime", m.getCreateTime());
                if (m.getSenderId() != null) {
                    com.smartlearing.smartlearning.modules.user.entity.User sender = userMapper
                            .selectById(m.getSenderId());
                    if (sender != null) {
                        map.put("senderNickname", sender.getNickname());
                        map.put("senderAvatar", sender.getAvatar());
                    }
                }
                return map;
            }).collect(java.util.stream.Collectors.toList());
        } catch (Exception e) {
            System.err.println("Error in getPrivateHistory: " + e.getMessage());
            e.printStackTrace();
            return new java.util.ArrayList<>();
        }
    }

    @Operation(summary = "调试：通过接口发送群消息")
    @PreAuthorize("isAuthenticated()")
    @org.springframework.web.bind.annotation.PostMapping("/group/{groupId}/send")
    // 通过 HTTP 方式向群聊发送消息。
    public boolean groupSend(Authentication auth,
            @org.springframework.web.bind.annotation.PathVariable Long groupId,
            @org.springframework.web.bind.annotation.RequestBody java.util.Map<String, Object> body) {
        Long senderId = Long.parseLong(auth.getName());
        ensureUserCanSendMessage(senderId);
        GroupMember currentMember = findGroupMember(groupId, senderId);
        if (currentMember == null)
            throw new IllegalArgumentException("Not a group member, cannot send");

        String content = String.valueOf(body == null ? "" : body.getOrDefault("content", ""));
        String messageType = String.valueOf(body.getOrDefault("messageType", "text"));
        String attachmentUrl = (String) body.get("attachmentUrl");
        String attachmentData = (String) body.get("attachmentData");
        if ("text".equals(messageType) || "emoji".equals(messageType) || "article".equals(messageType)) {
            if (content == null || content.isBlank())
                throw new IllegalArgumentException("Content cannot be empty");
        } else if ("image".equals(messageType) || "voice".equals(messageType)) {
            if (attachmentUrl == null || attachmentUrl.isBlank())
                throw new IllegalArgumentException("Attachment URL is required for image/voice messages");
        }

        GroupMessage gm = new GroupMessage();
        gm.setGroupId(groupId);
        gm.setSenderId(senderId);
        gm.setContent(content);
        gm.setMessageType(messageType);
        gm.setAttachmentUrl(attachmentUrl);
        gm.setAttachmentData(attachmentData);
        gm.setCreateTime(LocalDateTime.now());
        int inserted = groupMessageMapper.insert(gm);
        if (inserted <= 0 || gm.getId() == null) {
            throw new IllegalStateException("Failed to persist group message");
        }
        touchGroupMemberReadState(groupId, senderId, gm.getId());
        java.util.Map<String, Object> out = new java.util.HashMap<>();
        out.put("id", gm.getId());
        out.put("groupId", gm.getGroupId());
        out.put("senderId", gm.getSenderId());
        out.put("content", gm.getContent());
        out.put("messageType", gm.getMessageType());
        out.put("attachmentUrl", gm.getAttachmentUrl());
        out.put("attachmentData", gm.getAttachmentData());
        out.put("createTime", gm.getCreateTime());
        com.smartlearing.smartlearning.modules.user.entity.User sender = userMapper.selectById(senderId);
        if (sender != null) {
            out.put("senderNickname", sender.getNickname());
            out.put("senderAvatar", sender.getAvatar());
        }

        messagingTemplate.convertAndSend("/topic/chat/" + groupId, out);
        notifyGroupInboxMembers(groupId, out);
        return true;
    }
}



