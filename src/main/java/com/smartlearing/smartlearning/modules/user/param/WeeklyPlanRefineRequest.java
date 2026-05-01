package com.smartlearing.smartlearning.modules.user.param;
/**
 * 文件说明：WeeklyPlanRefine 参数或视图对象，用于 用户模块接口的入参与出参承载。
 */

public class WeeklyPlanRefineRequest {
  private String title;
  private String goal;
  private String context;
  private Integer dailyMinutes;

  public String getTitle() {
    return title;
  }

  public void setTitle(String title) {
    this.title = title;
  }

  public String getGoal() {
    return goal;
  }

  public void setGoal(String goal) {
    this.goal = goal;
  }

  public String getContext() {
    return context;
  }

  public void setContext(String context) {
    this.context = context;
  }

  public Integer getDailyMinutes() {
    return dailyMinutes;
  }

  public void setDailyMinutes(Integer dailyMinutes) {
    this.dailyMinutes = dailyMinutes;
  }
}
