package com.smartlearing.smartlearning.modules.user.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;
/**
 * 文件说明：UserFollow 实体类，映射 用户模块的数据表记录。
 */

@Data
@TableName("user_follow")
public class UserFollow {
  @TableId(type = IdType.AUTO)
  private Long id;

  private Long userId; // 关注者ID
  private Long followUserId; // 被关注者ID
  private String remark; // 备注名称

  private LocalDateTime createTime;
  private LocalDateTime updateTime;
  private Integer isDeleted = 0; // 软删除标志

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

  public Long getFollowUserId() {
    return followUserId;
  }

  public void setFollowUserId(Long followUserId) {
    this.followUserId = followUserId;
  }

  public String getRemark() {
    return remark;
  }

  public void setRemark(String remark) {
    this.remark = remark;
  }

  public LocalDateTime getCreateTime() {
    return createTime;
  }

  public void setCreateTime(LocalDateTime createTime) {
    this.createTime = createTime;
  }

  public LocalDateTime getUpdateTime() {
    return updateTime;
  }

  public void setUpdateTime(LocalDateTime updateTime) {
    this.updateTime = updateTime;
  }

  public Integer getIsDeleted() {
    return isDeleted;
  }

  public void setIsDeleted(Integer isDeleted) {
    this.isDeleted = isDeleted;
  }
}
