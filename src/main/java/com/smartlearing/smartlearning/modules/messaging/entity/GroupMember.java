package com.smartlearing.smartlearning.modules.messaging.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
/**
 * 文件说明：GroupMember 实体类，映射 消息模块的数据表记录。
 */

@TableName("group_member")
public class GroupMember {
  @TableId(type = IdType.AUTO)
  private Long id;
  private Long groupId;
  private Long userId;
  private Long lastReadMessageId;
  private LocalDateTime createTime;

  public Long getId() {
    return id;
  }

  public void setId(Long id) {
    this.id = id;
  }

  public Long getGroupId() {
    return groupId;
  }

  public void setGroupId(Long groupId) {
    this.groupId = groupId;
  }

  public Long getUserId() {
    return userId;
  }

  public void setUserId(Long userId) {
    this.userId = userId;
  }

  public LocalDateTime getCreateTime() {
    return createTime;
  }

  public void setCreateTime(LocalDateTime createTime) {
    this.createTime = createTime;
  }

  public Long getLastReadMessageId() {
    return lastReadMessageId;
  }

  public void setLastReadMessageId(Long lastReadMessageId) {
    this.lastReadMessageId = lastReadMessageId;
  }
}
