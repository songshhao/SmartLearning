package com.smartlearing.smartlearning.modules.notification.service.impl;

import com.smartlearing.smartlearning.modules.admin.service.SystemSettingsRuntimeService;
import com.smartlearing.smartlearning.modules.notification.service.NotificationService;
import com.smartlearing.smartlearning.modules.notification.entity.Notification;
import com.smartlearing.smartlearning.modules.notification.dao.NotificationMapper;
import com.smartlearing.smartlearning.modules.otp.service.MailService;
import com.smartlearing.smartlearning.modules.user.dao.UserMapper;
import com.smartlearing.smartlearning.modules.user.entity.User;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
/**
 * 文件说明：通知 服务实现，落地 通知模块的核心业务逻辑。
 */

@Service
public class NotificationServiceImpl implements NotificationService {
    private static final int MAX_CONTENT_LENGTH = 120;
    private static final String DEFAULT_SITE_NAME = "智学 AI 社区";

    private final NotificationMapper notificationMapper;
    private final SimpMessagingTemplate messagingTemplate;
    private final SystemSettingsRuntimeService systemSettingsRuntimeService;
    private final UserMapper userMapper;
    private final MailService mailService;
    private final String mailFrom;

    public NotificationServiceImpl(NotificationMapper notificationMapper, SimpMessagingTemplate messagingTemplate) {
        this(notificationMapper, messagingTemplate, null, null, null, "");
    }

    @Autowired
    public NotificationServiceImpl(NotificationMapper notificationMapper,
                                   SimpMessagingTemplate messagingTemplate,
                                   SystemSettingsRuntimeService systemSettingsRuntimeService,
                                   UserMapper userMapper,
                                   MailService mailService,
                                   @Value("${mail.from:${spring.mail.username:}}") String mailFrom) {
        this.notificationMapper = notificationMapper;
        this.messagingTemplate = messagingTemplate;
        this.systemSettingsRuntimeService = systemSettingsRuntimeService;
        this.userMapper = userMapper;
        this.mailService = mailService;
        this.mailFrom = mailFrom == null ? "" : mailFrom.trim();
    }

    @Override
    // 创建“回复了你”的通知。
  public void notifyReply(Long actorUserId, Long targetUserId, Long articleId, Long commentId, String content) {
        if (targetUserId == null || actorUserId == null) {
            return;
        }
        if (actorUserId.equals(targetUserId)) {
            return;
        }

        createNotification(targetUserId, "COMMENT_REPLY", content, actorUserId, articleId, commentId);
    }

    @Override
    // 创建“文章被点赞”的通知。
  public void notifyArticleLike(Long actorUserId, Long targetUserId, Long articleId) {
        if (targetUserId == null || actorUserId == null) {
            return;
        }
        if (actorUserId.equals(targetUserId)) {
            return;
        }

        createNotification(targetUserId, "ARTICLE_LIKE", "你的文章收到了新的点赞。", actorUserId, articleId, null);
    }

    @Override
    // 创建“文章被收藏”的通知。
  public void notifyArticleCollect(Long actorUserId, Long targetUserId, Long articleId) {
        if (targetUserId == null || actorUserId == null) {
            return;
        }
        if (actorUserId.equals(targetUserId)) {
            return;
        }

        createNotification(targetUserId, "ARTICLE_COLLECT", "你的文章被收藏了。", actorUserId, articleId, null);
    }

    @Override
    // 创建“评论被点赞”的通知。
  public void notifyCommentLike(Long actorUserId, Long targetUserId, Long articleId, Long commentId, String content) {
        if (targetUserId == null || actorUserId == null) {
            return;
        }
        if (actorUserId.equals(targetUserId)) {
            return;
        }

        createNotification(targetUserId, "COMMENT_LIKE", content, actorUserId, articleId, commentId);
    }

    @Override
    // 创建“有人关注你”的通知。
  public void notifyFollow(Long actorUserId, Long targetUserId) {
        if (targetUserId == null || actorUserId == null) {
            return;
        }
        if (actorUserId.equals(targetUserId)) {
            return;
        }

        createNotification(targetUserId, "FOLLOW", "有人关注了你。", actorUserId, null, null);
    }

    @Override
    // 创建“文章收到评论”的通知。
  public void notifyArticleComment(Long actorUserId, Long articleAuthorId, Long articleId, Long commentId, String content) {
        if (articleAuthorId == null || actorUserId == null) {
            return;
        }
        if (actorUserId.equals(articleAuthorId)) {
            return;
        }

        createNotification(articleAuthorId, "ARTICLE_COMMENT", content, actorUserId, articleId, commentId);
    }

    @Override
    // 创建管理员封禁用户的系统通知。
  public void notifyAdminUserBanned(Long targetUserId, String reason) {
        String safeReason = trimToNull(reason);
        if (safeReason == null) {
            safeReason = "违反社区规范，请联系管理员。";
        }

        String content = "你的账号已被管理员封禁。原因：" + safeReason + " 封禁期间你将无法发送内容。";

        createNotification(
                targetUserId,
                "ADMIN_USER_BANNED",
                content,
                null,
                null,
                null
        );
    }

    @Override
    // 创建管理员解除封禁的系统通知。
  public void notifyAdminUserUnbanned(Long targetUserId, String reason) {
        String safeReason = trimToNull(reason);
        if (safeReason == null) {
            safeReason = "经管理员核查，账号已恢复正常使用。";
        }

        String content = "你的账号已解除封禁。说明：" + safeReason + " 现在你可以恢复正常发言。";

        createNotification(
                targetUserId,
                "ADMIN_USER_UNBANNED",
                content,
                null,
                null,
                null
        );
    }

    @Override
    // 创建文章审核通过的系统通知。
  public void notifyAdminArticleApproved(Long targetUserId, Long articleId, String articleTitle) {
        StringBuilder content = new StringBuilder("你发布的文章已通过审核");
        String safeTitle = trimToNull(articleTitle);
        if (safeTitle != null) {
            content.append("：《").append(safeTitle).append("》");
        }
        content.append("。");

        createNotification(
                targetUserId,
                "ADMIN_ARTICLE_APPROVED",
                content.toString(),
                null,
                articleId,
                null
        );
    }
    @Override
    // 创建文章审核驳回的系统通知。
  public void notifyAdminArticleRejected(Long targetUserId, Long articleId, String articleTitle, String reason) {
        StringBuilder content = new StringBuilder("你发布的文章已被驳回");
        String safeTitle = trimToNull(articleTitle);
        if (safeTitle != null) {
            content.append("：《").append(safeTitle).append("》");
        }
        String safeReason = trimToNull(reason);
        if (safeReason != null) {
            content.append("，原因：").append(safeReason);
        }
        content.append("。请修改后重新提交。");

        createNotification(
                targetUserId,
                "ADMIN_ARTICLE_REJECTED",
                content.toString(),
                null,
                articleId,
                null
        );
    }

    @Override
    // 创建文章被后台删除的系统通知。
    public void notifyAdminArticleDeleted(Long targetUserId, Long articleId, String articleTitle) {
        StringBuilder content = new StringBuilder("你发布的文章已被管理员删除");
        String safeTitle = trimToNull(articleTitle);
        if (safeTitle != null) {
            content.append("：《").append(safeTitle).append("》");
        }
        content.append("。如有疑问请联系管理员。");

        createNotification(
                targetUserId,
                "ADMIN_ARTICLE_DELETED",
                content.toString(),
                null,
                null,
                null
        );
    }

    @Override
    // 创建学习小组成员被移出的系统通知。
    public void notifyStudyGroupMemberRemoved(Long operatorUserId, Long targetUserId, Long groupId, String groupName) {
        if (targetUserId == null) {
            return;
        }

        String safeGroupName = trimToNull(groupName);
        String content = safeGroupName == null
                ? "你已被群主移出学习小组。"
                : "你已被群主移出学习小组《" + safeGroupName + "》。";

        createNotification(
                targetUserId,
                "STUDY_GROUP_MEMBER_REMOVED",
                content,
                operatorUserId,
                null,
                null
        );
    }

    @Override
    // 创建学习小组拉人入组的系统通知。
    public void notifyStudyGroupMemberInvited(Long operatorUserId, Long targetUserId, Long groupId, String groupName) {
        if (targetUserId == null) {
            return;
        }

        String safeGroupName = trimToNull(groupName);
        String content = safeGroupName == null
                ? "你已被邀请加入一个新的学习小组。"
                : "你已被邀请加入学习小组《" + safeGroupName + "》。";

        createNotification(
                targetUserId,
                "STUDY_GROUP_MEMBER_INVITED",
                content,
                operatorUserId,
                null,
                null
        );
    }

    // 把通用通知字段落库成正式通知记录。
  private void createNotification(Long targetUserId, String type, String content, Long actorUserId, Long articleId, Long commentId) {
        if (targetUserId == null || type == null || type.trim().isEmpty()) {
            return;
        }

        SystemSettingsRuntimeService.RuntimeSettings settings = resolveRuntimeSettings();
        String safeType = type.trim();
        String safeContent = trimContent(content);

        if (settings.messageNotify()) {
            Notification n = new Notification();
            n.setUserId(targetUserId);
            n.setType(safeType);
            n.setContent(safeContent);
            n.setActorUserId(actorUserId);
            n.setArticleId(articleId);
            n.setCommentId(commentId);
            n.setIsRead(0);
            notificationMapper.insert(n);

            Map<String, Object> payload = new HashMap<>();
            payload.put("code", "NOTIFICATION_CREATED");
            payload.put("notificationId", n.getId());
            payload.put("type", n.getType());
            payload.put("targetUserId", targetUserId);
            messagingTemplate.convertAndSendToUser(String.valueOf(targetUserId), "/queue/notifications", payload);
        }

        if (settings.emailNotify()) {
            sendEmailNotification(targetUserId, settings.siteName(), safeType, safeContent);
        }
    }

    private SystemSettingsRuntimeService.RuntimeSettings resolveRuntimeSettings() {
        if (systemSettingsRuntimeService == null) {
            return new SystemSettingsRuntimeService.RuntimeSettings(
                    DEFAULT_SITE_NAME,
                    "让学习、创作与协作在同一条工作流里完成闭环。",
                    "open",
                    78,
                    512,
                    true,
                    true,
                    true,
                    false,
                    List.of("广告导流", "辱骂攻击", "违规课程售卖")
            );
        }
        return systemSettingsRuntimeService.resolve();
    }

    private void sendEmailNotification(Long targetUserId, String siteName, String type, String content) {
        if (userMapper == null || mailService == null || !StringUtils.hasText(mailFrom)) {
            return;
        }

        User targetUser = userMapper.selectById(targetUserId);
        if (targetUser == null || !StringUtils.hasText(targetUser.getEmail())) {
            return;
        }

        String safeSiteName = StringUtils.hasText(siteName) ? siteName.trim() : DEFAULT_SITE_NAME;
        String subject = safeSiteName + " - " + resolveMailSubject(type);
        String nickname = StringUtils.hasText(targetUser.getNickname()) ? targetUser.getNickname().trim() : "学习者";
        StringBuilder text = new StringBuilder();
        text.append("你好，").append(nickname).append("：\n\n");
        text.append(content).append("\n\n");
        text.append("请登录 ").append(safeSiteName).append(" 查看详情。");
        try {
            mailService.sendPlain(mailFrom, targetUser.getEmail().trim(), subject, text.toString());
        } catch (RuntimeException ignored) {
            // 邮件通知属于补充触达，不影响主流程。
        }
    }

    private String resolveMailSubject(String type) {
        String normalized = type == null ? "" : type.trim().toUpperCase();
        return switch (normalized) {
            case "ARTICLE_LIKE", "COMMENT_LIKE" -> "点赞提醒";
            case "ARTICLE_COLLECT" -> "收藏提醒";
            case "FOLLOW" -> "关注提醒";
            case "COMMENT_REPLY", "ARTICLE_COMMENT" -> "评论提醒";
            case "ADMIN_USER_BANNED", "ADMIN_USER_UNBANNED", "ADMIN_ARTICLE_REJECTED", "ADMIN_ARTICLE_APPROVED",
                 "ADMIN_ARTICLE_DELETED", "STUDY_GROUP_MEMBER_REMOVED", "STUDY_GROUP_MEMBER_INVITED" -> "系统通知";
            default -> "通知提醒";
        };
    }

    // 截断通知内容，避免正文过长影响展示。
  private String trimContent(String content) {
        String safe = content == null ? "" : content.trim();
        if (safe.length() <= MAX_CONTENT_LENGTH) {
            return safe;
        }
        return safe.substring(0, MAX_CONTENT_LENGTH) + "...";
    }

    // 把空白文本统一转成 null。
  private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
