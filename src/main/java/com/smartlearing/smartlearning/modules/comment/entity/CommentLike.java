package com.smartlearing.smartlearning.modules.comment.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
/**
 * 文件说明：CommentLike 实体类，映射 评论模块的数据表记录。
 */

@TableName("comment_like")
public class CommentLike {
  @TableId(type = IdType.AUTO)
  private Long id;
  private Long commentId;
  private Long userId;

  public Long getId() { return id; }
  public void setId(Long id) { this.id = id; }
  public Long getCommentId() { return commentId; }
  public void setCommentId(Long commentId) { this.commentId = commentId; }
  public Long getUserId() { return userId; }
  public void setUserId(Long userId) { this.userId = userId; }
}


