package com.smartlearing.smartlearning.modules.comment.param;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.smartlearing.smartlearning.modules.comment.entity.Comment;
import java.time.LocalDateTime;
/**
 * 文件说明：评论 参数或视图对象，用于 评论模块接口的入参与出参承载。
 */

public class CommentVO {
    private Long id;
    private Long articleId;
    private Long userId;
    private Long parentId;
    private Long replyToUserId;
    private String content;
    private Integer likeCount;
    @JsonProperty("isLiked")
    private Boolean isLiked;
    private Boolean isPinned;
    private LocalDateTime createTime;

    // Nested replies
    private java.util.List<CommentVO> replies;

    // User fields
    private String authorName;
    private String authorAvatar;
    private String replyToUserName;

    public CommentVO(Comment c) {
        this.id = c.getId();
        this.articleId = c.getArticleId();
        this.userId = c.getUserId();
        this.parentId = c.getParentId();
        this.replyToUserId = c.getReplyToUserId();
        this.content = c.getContent();
        this.likeCount = c.getLikeCount();
        this.isLiked = false;
        this.isPinned = c.getIsPinned();
        this.createTime = c.getCreateTime();
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getArticleId() {
        return articleId;
    }

    public void setArticleId(Long articleId) {
        this.articleId = articleId;
    }

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }

    public Long getParentId() {
        return parentId;
    }

    public void setParentId(Long parentId) {
        this.parentId = parentId;
    }

    public Long getReplyToUserId() {
        return replyToUserId;
    }

    public void setReplyToUserId(Long replyToUserId) {
        this.replyToUserId = replyToUserId;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }

    public Integer getLikeCount() {
        return likeCount;
    }

    public void setLikeCount(Integer likeCount) {
        this.likeCount = likeCount;
    }

    @JsonProperty("isLiked")
    public Boolean getIsLiked() {
        return isLiked;
    }

    @JsonProperty("isLiked")
    public void setIsLiked(Boolean isLiked) {
        this.isLiked = isLiked;
    }

    public Boolean getIsPinned() {
        return isPinned;
    }

    public void setIsPinned(Boolean isPinned) {
        this.isPinned = isPinned;
    }

    public LocalDateTime getCreateTime() {
        return createTime;
    }

    public void setCreateTime(LocalDateTime createTime) {
        this.createTime = createTime;
    }

    public java.util.List<CommentVO> getReplies() {
        return replies;
    }

    public void setReplies(java.util.List<CommentVO> replies) {
        this.replies = replies;
    }

    public String getAuthorName() {
        return authorName;
    }

    public void setAuthorName(String authorName) {
        this.authorName = authorName;
    }

    public String getAuthorAvatar() {
        return authorAvatar;
    }

    public void setAuthorAvatar(String authorAvatar) {
        this.authorAvatar = authorAvatar;
    }

    public String getReplyToUserName() {
        return replyToUserName;
    }

    public void setReplyToUserName(String replyToUserName) {
        this.replyToUserName = replyToUserName;
    }
}
