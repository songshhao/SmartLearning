package com.smartlearing.smartlearning.modules.user.param;
/**
 * 文件说明：StudyCard 参数或视图对象，用于 用户模块接口的入参与出参承载。
 */

public class StudyCardRequest {
  private String title;
  private String content;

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
}
