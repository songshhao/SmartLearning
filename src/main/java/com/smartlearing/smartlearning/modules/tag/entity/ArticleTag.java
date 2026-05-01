package com.smartlearing.smartlearning.modules.tag.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
/**
 * 文件说明：ArticleTag 实体类，映射 标签模块的数据表记录。
 */

@TableName("article_tag")
public class ArticleTag {
  @TableId(type = IdType.AUTO)
  private Long id;
  private Long articleId;
  private Long tagId;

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

  public Long getTagId() {
    return tagId;
  }

  public void setTagId(Long tagId) {
    this.tagId = tagId;
  }
}
