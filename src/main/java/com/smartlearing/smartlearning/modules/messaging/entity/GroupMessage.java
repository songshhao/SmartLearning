package com.smartlearing.smartlearning.modules.messaging.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
/**
 * 文件说明：GroupMessage 实体类，映射 消息模块的数据表记录。
 */

@TableName("group_message")
public class GroupMessage {
  @TableId(type = IdType.AUTO)
  private Long id;
  private Long groupId;
  private Long senderId;
  private String content;
  private String messageType; // 消息类型：text/image/emoji/voice/article
  private String attachmentUrl; // 附件URL（图片、语音文件等）
  private String attachmentData; // 附件额外数据（JSON格式）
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

  public Long getSenderId() {
    return senderId;
  }

  public void setSenderId(Long senderId) {
    this.senderId = senderId;
  }

  public String getContent() {
    return content;
  }

  public void setContent(String content) {
    this.content = content;
  }

  public LocalDateTime getCreateTime() {
    return createTime;
  }

  public void setCreateTime(LocalDateTime createTime) {
    this.createTime = createTime;
  }

  public String getMessageType() {
    return messageType;
  }

  public void setMessageType(String messageType) {
    this.messageType = messageType;
  }

  public String getAttachmentUrl() {
    return attachmentUrl;
  }

  public void setAttachmentUrl(String attachmentUrl) {
    this.attachmentUrl = attachmentUrl;
  }

  public String getAttachmentData() {
    return attachmentData;
  }

  public void setAttachmentData(String attachmentData) {
    this.attachmentData = attachmentData;
  }
}
