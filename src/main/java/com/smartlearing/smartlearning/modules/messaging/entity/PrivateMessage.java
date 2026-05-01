package com.smartlearing.smartlearning.modules.messaging.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;
/**
 * 文件说明：PrivateMessage 实体类，映射 消息模块的数据表记录。
 */

@TableName("private_message")
public class PrivateMessage {
  @TableId(type = IdType.AUTO)
  private Long id;
  private Long senderId;
  private Long receiverId;
  private String content;
  private String messageType; // 消息类型：text/image/emoji/voice/article
  private String attachmentUrl; // 附件URL（图片、语音文件等）
  private String attachmentData; // 附件额外数据（JSON格式）
  private Integer isRead; // 是否已读：0-未读，1-已读
  private LocalDateTime createTime;

  public Long getId() {
    return id;
  }

  public void setId(Long id) {
    this.id = id;
  }

  public Long getSenderId() {
    return senderId;
  }

  public void setSenderId(Long senderId) {
    this.senderId = senderId;
  }

  public Long getReceiverId() {
    return receiverId;
  }

  public void setReceiverId(Long receiverId) {
    this.receiverId = receiverId;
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

  public Integer getIsRead() {
    return isRead;
  }

  public void setIsRead(Integer isRead) {
    this.isRead = isRead;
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
