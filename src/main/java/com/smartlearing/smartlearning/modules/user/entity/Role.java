package com.smartlearing.smartlearning.modules.user.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
/**
 * 文件说明：角色 实体类，映射 用户模块的数据表记录。
 */

@Data
@TableName("role")
public class Role {
  @TableId(type = IdType.AUTO)
  private Long id;
  private String code;
  private String name;

  public void setCode(String code) {
    this.code = code;
  }

  public void setName(String name) {
    this.name = name;
  }

  public Long getId() {
    return id;
  }

  public String getCode() {
    return code;
  }

  public String getName() {
    return name;
  }
}
