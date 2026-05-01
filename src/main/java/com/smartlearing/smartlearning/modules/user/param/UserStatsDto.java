package com.smartlearing.smartlearning.modules.user.param;

import lombok.Data;
/**
 * 文件说明：UserStats 参数或视图对象，用于 用户模块接口的入参与出参承载。
 */

@Data
public class UserStatsDto {
  private Integer articleCount = 0; // 文章数量
  private Integer totalLikes = 0; // 总获赞数
  private Integer totalViews = 0; // 总阅读数
  private Integer followingCount = 0; // 关注数
  private Integer followerCount = 0; // 粉丝数

  public UserStatsDto() {
  }

  public UserStatsDto(Integer articleCount, Integer totalLikes, Integer totalViews,
      Integer followingCount, Integer followerCount) {
    this.articleCount = articleCount != null ? articleCount : 0;
    this.totalLikes = totalLikes != null ? totalLikes : 0;
    this.totalViews = totalViews != null ? totalViews : 0;
    this.followingCount = followingCount != null ? followingCount : 0;
    this.followerCount = followerCount != null ? followerCount : 0;
  }

  public Integer getArticleCount() {
    return articleCount;
  }

  public Integer getTotalLikes() {
    return totalLikes;
  }

  public Integer getTotalViews() {
    return totalViews;
  }

  public Integer getFollowingCount() {
    return followingCount;
  }

  public Integer getFollowerCount() {
    return followerCount;
  }
}
