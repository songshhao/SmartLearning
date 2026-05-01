package com.smartlearing.smartlearning.modules.user.param;
/**
 * 文件说明：QuizBuilder 参数或视图对象，用于 用户模块接口的入参与出参承载。
 */

public class QuizBuilderRequest {
  private String title;
  private String content;
  private Integer questionCount;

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

  public Integer getQuestionCount() {
    return questionCount;
  }

  public void setQuestionCount(Integer questionCount) {
    this.questionCount = questionCount;
  }
}
