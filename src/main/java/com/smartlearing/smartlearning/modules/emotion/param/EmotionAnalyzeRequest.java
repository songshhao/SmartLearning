package com.smartlearing.smartlearning.modules.emotion.param;

import lombok.Data;

@Data
public class EmotionAnalyzeRequest {
  private String title;
  private String content;
  private String sourceType;
  private Long sourceRefId;

  public String getTitle() {
    return title;
  }

  public void setTitle(String title) {
    this.title = title;
  }

  public String getContent() {
    return content;
  }

  public void setContent(String content) {
    this.content = content;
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
}
