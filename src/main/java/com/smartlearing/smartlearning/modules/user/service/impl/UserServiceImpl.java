package com.smartlearing.smartlearning.modules.user.service.impl;

import com.smartlearing.smartlearning.modules.user.service.UserService;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.smartlearing.smartlearning.modules.article.entity.Article;
import com.smartlearing.smartlearning.modules.article.dao.ArticleMapper;
import com.smartlearing.smartlearning.modules.user.param.UserStatsDto;
import com.smartlearing.smartlearning.modules.user.entity.User;
import com.smartlearing.smartlearning.modules.user.dao.UserMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
/**
 * 文件说明：用户 服务实现，落地 用户模块的核心业务逻辑。
 */

@Service
public class UserServiceImpl implements UserService {

  @Autowired
  private UserMapper userMapper;

  @Autowired
  private ArticleMapper articleMapper;

  /**
   * 获取用户统计信息
   */
  public UserStatsDto getUserStats(Long userId) {
    // 获取用户基本信息
    User user = userMapper.selectById(userId);
    if (user == null) {
      return new UserStatsDto();
    }

    // 统计用户的文章数量（已发布的文章，排除草稿和已删除）
    QueryWrapper<Article> articleQw = new QueryWrapper<>();
    articleQw.eq("user_id", userId).eq("is_draft", 0).eq("is_deleted", 0);
    Long articleCountLong = articleMapper.selectCount(articleQw);
    Integer articleCount = articleCountLong != null ? articleCountLong.intValue() : 0;

    // 调试日志
    System.out.println("UserService.getUserStats - userId: " + userId + ", articleCount: " + articleCount);

    Integer totalLikes = user.getLikedCollectCount() != null ? user.getLikedCollectCount() : 0; // 使用用户表的获赞数
    Integer totalViews = 0; // 暂不统计阅读数

    // 获取关注数和粉丝数（直接从user表获取）
    Integer followingCount = user.getFollowCount() != null ? user.getFollowCount() : 0;
    Integer followerCount = user.getFollowerCount() != null ? user.getFollowerCount() : 0;

    return new UserStatsDto(articleCount, totalLikes, totalViews, followingCount, followerCount);
  }

  /**
   * 获取用户关注列表（简化实现，暂时返回空列表）
   */
  public Map<String, Object> getUserFollowing(Long userId, int page, int size) {
    // 简化实现：暂时返回空列表
    Map<String, Object> result = new HashMap<>();
    result.put("records", List.of());
    result.put("total", 0);
    result.put("size", size);
    result.put("current", page);
    result.put("pages", 0);

    return result;
  }

  /**
   * 获取用户粉丝列表（简化实现，暂时返回空列表）
   */
  public Map<String, Object> getUserFollowers(Long userId, int page, int size) {
    // 简化实现：暂时返回空列表
    Map<String, Object> result = new HashMap<>();
    result.put("records", List.of());
    result.put("total", 0);
    result.put("size", size);
    result.put("current", page);
    result.put("pages", 0);

    return result;
  }

}
