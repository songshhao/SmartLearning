package com.smartlearing.smartlearning.modules.user.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
/**
 * 文件说明：UserBlock 实体类，映射 用户模块的数据表记录。
 */

@TableName("user_block")
public class UserBlock {
  @TableId(type = IdType.AUTO)
  private Long id;
  private Long userId;
  private Long blockedUserId;

  public Long getId() {
    return id;
  }

  public void setId(Long id) {
    this.id = id;
  }

  public Long getUserId() {
    return userId;
  }

  public void setUserId(Long userId) {
    this.userId = userId;
  }

  public Long getBlockedUserId() {
    return blockedUserId;
  }

  public void setBlockedUserId(Long blockedUserId) {
    this.blockedUserId = blockedUserId;
  }
}
