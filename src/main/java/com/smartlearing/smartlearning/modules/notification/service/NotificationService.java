package com.smartlearing.smartlearning.modules.notification.service;
/**
 * 文件说明：通知 服务接口，定义 通知模块的业务能力。
 */

public interface NotificationService {
    void notifyReply(Long actorUserId, Long targetUserId, Long articleId, Long commentId, String content);

    void notifyArticleLike(Long actorUserId, Long targetUserId, Long articleId);

    void notifyArticleCollect(Long actorUserId, Long targetUserId, Long articleId);

    void notifyCommentLike(Long actorUserId, Long targetUserId, Long articleId, Long commentId, String content);

    void notifyFollow(Long actorUserId, Long targetUserId);

    void notifyArticleComment(Long actorUserId, Long articleAuthorId, Long articleId, Long commentId, String content);

    void notifyAdminUserBanned(Long targetUserId, String reason);

    void notifyAdminUserUnbanned(Long targetUserId, String reason);

    void notifyAdminArticleRejected(Long targetUserId, Long articleId, String articleTitle, String reason);

    void notifyAdminArticleApproved(Long targetUserId, Long articleId, String articleTitle);

    void notifyAdminArticleDeleted(Long targetUserId, Long articleId, String articleTitle);

    void notifyStudyGroupMemberRemoved(Long operatorUserId, Long targetUserId, Long groupId, String groupName);

    void notifyStudyGroupMemberInvited(Long operatorUserId, Long targetUserId, Long groupId, String groupName);
}
