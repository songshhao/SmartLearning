package com.smartlearing.smartlearning.modules.emotion.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("emotion_record")
public class EmotionRecord {
  @TableId(type = IdType.AUTO)
  private Long id;
  private Long userId;
  private String sourceType;
  private Long sourceRefId;
  private String title;
  private String excerpt;
  private String emotionLabel;
  private Integer positiveScore;
  private Integer negativeScore;
  private Integer confidenceScore;
  private String emotionTagsJson;
  private String suggestionJson;
  private LocalDateTime createTime;
  private LocalDateTime updateTime;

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

  public String getSourceType() {
    return sourceType;
  }

  public void setSourceType(String sourceType) {
    this.sourceType = sourceType;
  }

  public Long getSourceRefId() {
    return sourceRefId;
  }

  public void setSourceRefId(Long sourceRefId) {
    this.sourceRefId = sourceRefId;
  }

  public String getTitle() {
    return title;
  }

  public void setTitle(String title) {
    this.title = title;
  }

  public String getExcerpt() {
    return excerpt;
  }

  public void setExcerpt(String excerpt) {
    this.excerpt = excerpt;
  }

  public String getEmotionLabel() {
    return emotionLabel;
  }

  public void setEmotionLabel(String emotionLabel) {
    this.emotionLabel = emotionLabel;
  }

  public Integer getPositiveScore() {
    return positiveScore;
  }

  public void setPositiveScore(Integer positiveScore) {
    this.positiveScore = positiveScore;
  }

  public Integer getNegativeScore() {
    return negativeScore;
  }

  public void setNegativeScore(Integer negativeScore) {
    this.negativeScore = negativeScore;
  }

  public Integer getConfidenceScore() {
    return confidenceScore;
  }

  public void setConfidenceScore(Integer confidenceScore) {
    this.confidenceScore = confidenceScore;
  }

  public String getEmotionTagsJson() {
    return emotionTagsJson;
  }

  public void setEmotionTagsJson(String emotionTagsJson) {
    this.emotionTagsJson = emotionTagsJson;
  }

  public String getSuggestionJson() {
    return suggestionJson;
  }

  public void setSuggestionJson(String suggestionJson) {
    this.suggestionJson = suggestionJson;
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
}
