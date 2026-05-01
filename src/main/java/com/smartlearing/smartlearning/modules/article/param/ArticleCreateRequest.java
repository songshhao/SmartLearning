package com.smartlearing.smartlearning.modules.article.param;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 文件说明：ArticleCreate 参数或视图对象，用于 文章模块接口的入参与出参承载。
 */
public class ArticleCreateRequest {
  @Schema(description = "标题", example = "我的第一篇笔记")
  private String title;
  @Schema(description = "内容", example = "这里是正文……")
  private String content;
  @Schema(description = "封面URL")
  private String cover;
  @Schema(description = "媒体类型", example = "text|images|video")
  private String mediaType;
  @Schema(description = "图片数组", example = "[\"https://.../1.jpg\", \"https://.../2.jpg\"]")
  private String imagesJson;
  @Schema(description = "视频URL")
  private String videoUrl;
  @Schema(description = "内容类型", example = "article|ai_article|video")
  private String contentType;
  @Schema(description = "可见性", example = "public|private")
  private String visibility;
  @Schema(description = "统一媒体URL")
  private String mediaUrl;
  @Schema(description = "统一封面URL")
  private String coverUrl;
  @Schema(description = "内容摘要")
  private String excerpt;
  @Schema(description = "是否草稿(0/1)")
  private Integer isDraft;
  @Schema(description = "是否保存为草稿（优先级高于审核）", example = "false")
  private Boolean saveAsDraft;
  @Schema(description = "标签ID列表", example = "[1,2,3]")
  private java.util.List<Long> tagIds;
  @Schema(description = "??????", example = "[\"Java\",\"??\"]")
  private java.util.List<String> tagNames;
  @Schema(description = "AI ??", example = "???????????")
  private String summaryAi;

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

  public String getCover() {
    return cover;
  }

  public void setCover(String cover) {
    this.cover = cover;
  }

  public Integer getIsDraft() {
    return isDraft;
  }

  public void setIsDraft(Integer isDraft) {
    this.isDraft = isDraft;
  }

  public String getMediaType() {
    return mediaType;
  }

  public void setMediaType(String mediaType) {
    this.mediaType = mediaType;
  }

  public String getImagesJson() {
    return imagesJson;
  }

  public void setImagesJson(String imagesJson) {
    this.imagesJson = imagesJson;
  }

  public String getVideoUrl() {
    return videoUrl;
  }

  public void setVideoUrl(String videoUrl) {
    this.videoUrl = videoUrl;
  }

  public String getContentType() {
    return contentType;
  }

  public void setContentType(String contentType) {
    this.contentType = contentType;
  }

  public String getVisibility() {
    return visibility;
  }

  public void setVisibility(String visibility) {
    this.visibility = visibility;
  }

  public String getMediaUrl() {
    return mediaUrl;
  }

  public void setMediaUrl(String mediaUrl) {
    this.mediaUrl = mediaUrl;
  }

  public String getCoverUrl() {
    return coverUrl;
  }

  public void setCoverUrl(String coverUrl) {
    this.coverUrl = coverUrl;
  }

  public String getExcerpt() {
    return excerpt;
  }

  public void setExcerpt(String excerpt) {
    this.excerpt = excerpt;
  }

  public java.util.List<Long> getTagIds() {
    return tagIds;
  }

  public void setTagIds(java.util.List<Long> tagIds) {
    this.tagIds = tagIds;
  }

  public java.util.List<String> getTagNames() {
    return tagNames;
  }

  public void setTagNames(java.util.List<String> tagNames) {
    this.tagNames = tagNames;
  }

  public String getSummaryAi() {
    return summaryAi;
  }

  public void setSummaryAi(String summaryAi) {
    this.summaryAi = summaryAi;
  }

  public Boolean getSaveAsDraft() {
    return saveAsDraft;
  }

  public void setSaveAsDraft(Boolean saveAsDraft) {
    this.saveAsDraft = saveAsDraft;
  }
}
