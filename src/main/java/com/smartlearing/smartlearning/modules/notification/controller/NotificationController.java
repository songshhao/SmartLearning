package com.smartlearing.smartlearning.modules.notification.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.smartlearing.smartlearning.modules.notification.entity.Notification;
import com.smartlearing.smartlearning.modules.notification.dao.NotificationMapper;
import com.smartlearing.smartlearning.modules.user.entity.User;
import com.smartlearing.smartlearning.modules.user.dao.UserMapper;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
/**
 * 文件说明：通知模块控制器，负责该模块的接口入口与请求编排。
 */

@Tag(name = "通知")
@RestController
@RequestMapping("/api/notification")
public class NotificationController {

  private static final List<String> ADMIN_NOTIFICATION_TYPES = List.of("ADMIN_USER_BANNED", "ADMIN_USER_UNBANNED", "ADMIN_ARTICLE_REJECTED", "ADMIN_ARTICLE_APPROVED", "ADMIN_ARTICLE_DELETED");
  private static final List<String> SYSTEM_NOTIFICATION_TYPES = List.of("SYSTEM", "STUDY_GROUP_MEMBER_REMOVED");

  private final NotificationMapper notificationMapper;
  private final UserMapper userMapper;

  public NotificationController(NotificationMapper notificationMapper, UserMapper userMapper) {
    this.notificationMapper = notificationMapper;
    this.userMapper = userMapper;
  }

  @Operation(summary = "通知列表（基础）")
  @PreAuthorize("isAuthenticated()")
  @GetMapping(value = "/list", params = "!rich")
  // 返回基础通知分页列表。
  public IPage<Notification> list(
      Authentication auth,
      @RequestParam(defaultValue = "1") long page,
      @RequestParam(defaultValue = "10") long size) {
    Long userId = parseUserId(auth);
    QueryWrapper<Notification> qw = new QueryWrapper<>();
    qw.eq("user_id", userId).orderByDesc("create_time");
    return notificationMapper.selectPage(new Page<>(page, size), qw);
  }

  @Operation(summary = "通知列表")
  @PreAuthorize("isAuthenticated()")
  @GetMapping(value = "/list", params = "rich")
  // 返回包含标题、跳转链接等增强字段的通知列表。
  public Map<String, Object> listWithRich(
      Authentication auth,
      @RequestParam(defaultValue = "1") long page,
      @RequestParam(defaultValue = "10") long size,
      @RequestParam(defaultValue = "false") boolean rich,
      @RequestParam(required = false) String type,
      @RequestParam(required = false) String status) {
    Long userId = parseUserId(auth);
    QueryWrapper<Notification> qw = new QueryWrapper<>();
    qw.eq("user_id", userId);

    if (type != null && !"all".equalsIgnoreCase(type)) {
      List<String> dbTypes = mapTypeToDbTypes(type);
      if (dbTypes.isEmpty()) {
        qw.eq("id", -1L);
      } else if (dbTypes.size() == 1) {
        qw.eq("type", dbTypes.get(0));
      } else {
        qw.in("type", dbTypes);
      }
    }

    if (status != null && !"all".equalsIgnoreCase(status)) {
      if ("unread".equalsIgnoreCase(status)) {
        qw.eq("is_read", 0);
      } else if ("read".equalsIgnoreCase(status)) {
        qw.eq("is_read", 1);
      }
    }

    qw.orderByDesc("create_time");
    IPage<Notification> pageData = notificationMapper.selectPage(new Page<>(page, size), qw);

    Map<String, Object> resp = new HashMap<>();
    resp.put("total", pageData.getTotal());
    resp.put("size", pageData.getSize());
    resp.put("current", pageData.getCurrent());

    if (!rich) {
      resp.put("list", pageData.getRecords());
      return resp;
    }

    resp.put("list", buildRichList(pageData.getRecords()));
    return resp;
  }

  @Operation(summary = "通知列表（增强）")
  @PreAuthorize("isAuthenticated()")
  @GetMapping("/list-rich")
  // 兼容旧接口命名的增强通知列表入口。
  public Map<String, Object> listRich(
      Authentication auth,
      @RequestParam(defaultValue = "1") long page,
      @RequestParam(defaultValue = "10") long size) {
    return listWithRich(auth, page, size, true, "all", "all");
  }

  @Operation(summary = "标记通知已读")
  @PreAuthorize("isAuthenticated()")
  @PostMapping("/{id}/read")
  // 将单条通知标记为已读。
  public boolean read(@PathVariable Long id, Authentication auth) {
    Long userId = parseUserId(auth);
    UpdateWrapper<Notification> uw = new UpdateWrapper<>();
    uw.eq("id", id).eq("user_id", userId).set("is_read", 1);
    return notificationMapper.update(null, uw) > 0;
  }

  @Operation(summary = "删除单条通知")
  @PreAuthorize("isAuthenticated()")
  @org.springframework.web.bind.annotation.DeleteMapping("/{id}")
  // 删除当前用户自己的单条通知。
  public boolean delete(@PathVariable Long id, Authentication auth) {
    Long userId = parseUserId(auth);
    QueryWrapper<Notification> qw = new QueryWrapper<>();
    qw.eq("id", id).eq("user_id", userId);
    return notificationMapper.delete(qw) > 0;
  }

  @Operation(summary = "未读数量")
  @PreAuthorize("isAuthenticated()")
  @GetMapping("/unread-count")
  // 统计当前用户各类通知的未读数量。
  public Map<String, Object> unreadCount(Authentication auth) {
    Long userId = parseUserId(auth);

    QueryWrapper<Notification> totalQw = new QueryWrapper<>();
    totalQw.eq("user_id", userId).eq("is_read", 0);
    long totalCount = notificationMapper.selectCount(totalQw);

    long likeCount = countUnreadByTypes(userId, List.of("ARTICLE_LIKE", "COMMENT_LIKE"));
    long commentCount = countUnreadByTypes(userId, withAdminTypes("COMMENT_REPLY", "ARTICLE_COMMENT"));
    long followCount = countUnreadByTypes(userId, List.of("FOLLOW"));
    long collectCount = countUnreadByTypes(userId, List.of("ARTICLE_COLLECT"));

    Map<String, Object> result = new HashMap<>();
    result.put("count", totalCount);
    result.put("all", totalCount);
    result.put("like", likeCount);
    result.put("comment", commentCount);
    result.put("follow", followCount);
    result.put("collect", collectCount);
    return result;
  }

  @Operation(summary = "批量标记已读")
  @PreAuthorize("isAuthenticated()")
  @PostMapping("/read-batch")
  // 批量标记多条通知为已读。
  public boolean readBatch(Authentication auth, @RequestBody List<Long> ids) {
    Long userId = parseUserId(auth);
    if (ids == null || ids.isEmpty()) {
      return true;
    }
    UpdateWrapper<Notification> uw = new UpdateWrapper<>();
    uw.in("id", ids).eq("user_id", userId).set("is_read", 1);
    return notificationMapper.update(null, uw) > 0;
  }

  @Operation(summary = "全部标记已读")
  @PreAuthorize("isAuthenticated()")
  @PostMapping("/read-all")
  // 将当前用户的通知全部标记为已读。
  public boolean readAll(Authentication auth) {
    Long userId = parseUserId(auth);
    UpdateWrapper<Notification> uw = new UpdateWrapper<>();
    uw.eq("user_id", userId).set("is_read", 1);
    return notificationMapper.update(null, uw) > 0;
  }

  // 在筛选类型中补充管理员系统通知类型。
  private List<String> withAdminTypes(String... types) {
    List<String> result = new ArrayList<>();
    if (types != null && types.length > 0) {
      result.addAll(List.of(types));
    }
    result.addAll(ADMIN_NOTIFICATION_TYPES);
    return result;
  }

  // 统计指定类型集合的未读通知数量。
  private long countUnreadByTypes(Long userId, List<String> types) {
    if (types == null || types.isEmpty()) {
      return 0L;
    }

    QueryWrapper<Notification> qw = new QueryWrapper<>();
    qw.eq("user_id", userId).eq("is_read", 0);
    if (types.size() == 1) {
      qw.eq("type", types.get(0));
    } else {
      qw.in("type", types);
    }
    return notificationMapper.selectCount(qw);
  }

  // 把通知实体转换成前端更易消费的增强结构。
  private List<Map<String, Object>> buildRichList(List<Notification> records) {
    List<Map<String, Object>> result = new ArrayList<>();
    if (records == null || records.isEmpty()) {
      return result;
    }

    Set<Long> actorIds = new HashSet<>();
    for (Notification n : records) {
      if (n.getActorUserId() != null) {
        actorIds.add(n.getActorUserId());
      }
    }

    Map<Long, User> actorMap = new HashMap<>();
    if (!actorIds.isEmpty()) {
      List<User> users = userMapper.selectBatchIds(actorIds);
      if (users != null) {
        for (User user : users) {
          actorMap.put(user.getId(), user);
        }
      }
    }

    for (Notification n : records) {
      Map<String, Object> item = new HashMap<>();
      item.put("id", n.getId());
      item.put("type", n.getType());
      item.put("frontType", mapDbTypeToFrontType(n.getType()));
      item.put("title", getNotificationTitle(n.getType()));
      item.put("content", getNotificationContent(n));
      item.put("isRead", n.getIsRead());
      item.put("createTime", n.getCreateTime());
      item.put("articleId", n.getArticleId());
      item.put("commentId", n.getCommentId());
      item.put("relatedUrl", getRelatedUrl(n));

      Map<String, Object> actor = new HashMap<>();
      actor.put("id", n.getActorUserId());
      User actorUser = n.getActorUserId() == null ? null : actorMap.get(n.getActorUserId());
      if (actorUser != null) {
        actor.put("nickname", actorUser.getNickname());
        actor.put("avatar", actorUser.getAvatar());
      }
      item.put("actor", actor);
      result.add(item);
    }

    return result;
  }

  // 把前端筛选类型映射成数据库中的通知类型集合。
  private List<String> mapTypeToDbTypes(String frontType) {
    String normalized = String.valueOf(frontType == null ? "" : frontType).trim().toLowerCase();
    switch (normalized) {
      case "like":
        return List.of("ARTICLE_LIKE", "COMMENT_LIKE");
      case "comment":
        return withAdminTypes("COMMENT_REPLY", "ARTICLE_COMMENT");
      case "follow":
        return List.of("FOLLOW");
      case "collect":
        return List.of("ARTICLE_COLLECT");
      case "system":
        return withAdminTypes(SYSTEM_NOTIFICATION_TYPES.toArray(new String[0]));
      default:
        String directType = String.valueOf(frontType == null ? "" : frontType).trim().toUpperCase();
        return switch (directType) {
          case "ARTICLE_LIKE", "COMMENT_LIKE", "COMMENT_REPLY", "ARTICLE_COMMENT", "FOLLOW", "ARTICLE_COLLECT", "SYSTEM", "STUDY_GROUP_MEMBER_REMOVED", "ADMIN_USER_BANNED", "ADMIN_USER_UNBANNED", "ADMIN_ARTICLE_REJECTED", "ADMIN_ARTICLE_APPROVED", "ADMIN_ARTICLE_DELETED" -> List.of(directType);
          default -> List.of();
        };
    }
  }

  // 把数据库通知类型转换成前端统一分类。
  private String mapDbTypeToFrontType(String dbType) {
    if (dbType == null) {
      return "system";
    }
    return switch (dbType) {
      case "ARTICLE_LIKE", "COMMENT_LIKE" -> "like";
      case "COMMENT_REPLY", "ARTICLE_COMMENT", "ADMIN_USER_BANNED", "ADMIN_USER_UNBANNED", "ADMIN_ARTICLE_REJECTED", "ADMIN_ARTICLE_APPROVED", "ADMIN_ARTICLE_DELETED" -> "comment";
      case "FOLLOW" -> "follow";
      case "ARTICLE_COLLECT" -> "collect";
      case "STUDY_GROUP_MEMBER_REMOVED" -> "system";
      default -> "system";
    };
  }

  // 为不同通知类型生成前端展示标题。
  private String getNotificationTitle(String dbType) {
    if (dbType == null) {
      return "系统通知";
    }
    return switch (dbType) {
      case "ARTICLE_LIKE" -> "文章获赞提醒";
      case "COMMENT_LIKE" -> "评论获赞提醒";
      case "COMMENT_REPLY" -> "评论回复提醒";
      case "ARTICLE_COMMENT" -> "文章评论提醒";
      case "FOLLOW" -> "新增关注提醒";
      case "ARTICLE_COLLECT" -> "文章收藏提醒";
      case "ADMIN_USER_BANNED" -> "账号封禁通知";
      case "ADMIN_USER_UNBANNED" -> "账号解封通知";
      case "ADMIN_ARTICLE_REJECTED" -> "文章驳回通知";
      case "ADMIN_ARTICLE_APPROVED" -> "文章通过通知";
      case "ADMIN_ARTICLE_DELETED" -> "文章删除通知";
      case "STUDY_GROUP_MEMBER_REMOVED" -> "学习小组通知";
      default -> "系统通知";
    };
  }

  // 兼容历史英文通知内容，统一返回中文展示文案。
  private String getNotificationContent(Notification notification) {
    if (notification == null) {
      return "系统已发送新的提醒，请查看详情。";
    }

    String raw = notification.getContent();
    String normalized = raw == null ? "" : raw.trim();
    if (normalized.isEmpty()) {
      return getNotificationContentFallback(notification.getType());
    }

    return switch (normalized) {
      case "You received a like" -> "你的文章收到了新的点赞。";
      case "You received a collect" -> "你的文章被收藏了。";
      case "You received a follow" -> "有人关注了你。";
      default -> normalized;
    };
  }

  // 为缺省通知正文提供中文兜底。
  private String getNotificationContentFallback(String dbType) {
    if (dbType == null) {
      return "系统已发送新的提醒，请查看详情。";
    }

    return switch (dbType) {
      case "ARTICLE_LIKE" -> "你的文章收到了新的点赞。";
      case "COMMENT_LIKE" -> "你的评论收到了新的点赞。";
      case "COMMENT_REPLY" -> "你收到了新的评论回复。";
      case "ARTICLE_COMMENT" -> "你的文章收到了新的评论。";
      case "FOLLOW" -> "有人关注了你。";
      case "ARTICLE_COLLECT" -> "你的文章被收藏了。";
      default -> "系统已发送新的提醒，请查看详情。";
    };
  }

  // 根据通知内容构造可跳转的关联页面地址。
  private String getRelatedUrl(Notification notification) {
    if (notification == null) {
      return null;
    }
    if (notification.getArticleId() != null) {
      if (notification.getCommentId() != null) {
        return "/article/" + notification.getArticleId()
            + "?commentId=" + notification.getCommentId()
            + "#comment-" + notification.getCommentId();
      }
      return "/article/" + notification.getArticleId();
    }
    if ("FOLLOW".equals(notification.getType()) && notification.getActorUserId() != null) {
      return "/user/" + notification.getActorUserId();
    }
    return null;
  }

  // 从认证主体中解析当前用户 ID。
  private Long parseUserId(Authentication auth) {
    if (auth == null || auth.getPrincipal() == null) {
      return 0L;
    }
    try {
      return Long.parseLong(String.valueOf(auth.getPrincipal()));
    } catch (NumberFormatException e) {
      return 0L;
    }
  }
}




