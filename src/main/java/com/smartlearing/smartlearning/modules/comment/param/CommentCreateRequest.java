package com.smartlearing.smartlearning.modules.comment.param;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 文件说明：CommentCreate 参数或视图对象，用于 评论模块接口的入参与出参承载。
 */
@Schema(name = "CommentCreateRequest", description = "顶级评论：只传 articleId、content；\n回复他人：需同时传 parentId（被回复评论ID）与 replyToUserId（被回复评论作者ID）以触发通知。", example = "{\n  \"articleId\": 123,\n  \"content\": \"第一条评论\"\n}")
public class CommentCreateRequest {
  @Schema(description = "文章ID", example = "123")
  private Long articleId;
  @Schema(description = "父评论ID(回复评论时传)")
  private Long parentId;
  @Schema(description = "被回复用户ID(回复评论时传)")
  private Long replyToUserId;
  @Schema(description = "评论内容")
  private String content;

  public Long getArticleId() {
    return articleId;
  }

  public void setArticleId(Long articleId) {
    this.articleId = articleId;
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
}
