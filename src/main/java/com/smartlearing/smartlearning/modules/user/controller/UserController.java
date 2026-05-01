package com.smartlearing.smartlearning.modules.user.controller;
import com.smartlearing.smartlearning.modules.user.service.UserService;

import com.smartlearing.smartlearning.modules.user.entity.User;
import com.smartlearing.smartlearning.modules.user.dao.UserMapper;
import com.smartlearing.smartlearning.modules.user.param.UserStatsDto;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;
/**
 * 文件说明：用户模块控制器，负责该模块的接口入口与请求编排。
 */

@Tag(name = "用户主页")
@RestController
@RequestMapping("/api/user")
public class UserController {

  @Autowired
  private UserMapper userMapper;

  @Autowired
  private UserService userService;

  @Operation(summary = "获取用户详细信息")
  @GetMapping("/{id}/profile")
  // 返回用户主页公开资料，主动过滤密码等敏感字段。
  public ResponseEntity<Map<String, Object>> getUserProfile(
      @Parameter(description = "用户ID") @PathVariable Long id) {

    User user = userMapper.selectById(id);
    if (user == null || user.getIsDeleted() == 1) {
      return ResponseEntity.notFound().build();
    }

    // 构建用户信息响应，排除敏感信息
    Map<String, Object> userInfo = new HashMap<>();
    userInfo.put("id", user.getId());
    userInfo.put("username", user.getUsername());
    userInfo.put("nickname", user.getNickname());
    userInfo.put("avatar", user.getAvatar());
    userInfo.put("bio", user.getBio());
    userInfo.put("backgroundImage", user.getBackgroundImage());
    userInfo.put("gender", user.getGender());
    userInfo.put("birthday", user.getBirthday());
    userInfo.put("country", user.getCountry());
    userInfo.put("province", user.getProvince());
    userInfo.put("city", user.getCity());
    userInfo.put("district", user.getDistrict());
    userInfo.put("occupation", user.getOccupation());
    userInfo.put("school", user.getSchool());
    userInfo.put("createTime", user.getCreateTime());
    userInfo.put("status", user.getStatus());

    return ResponseEntity.ok(userInfo);
  }

  @Operation(summary = "获取用户统计信息")
  @GetMapping("/{id}/stats")
  // 汇总用户主页统计信息，并转换成前端直接消费的响应结构。
  public ResponseEntity<Map<String, Object>> getUserStats(
      @Parameter(description = "用户ID") @PathVariable Long id) {

    User user = userMapper.selectById(id);
    if (user == null || user.getIsDeleted() == 1) {
      return ResponseEntity.notFound().build();
    }

    UserStatsDto stats = userService.getUserStats(id);

    // 转换为Map格式以确保JSON序列化
    Map<String, Object> response = new HashMap<>();
    response.put("articleCount", stats.getArticleCount());
    response.put("totalLikes", stats.getTotalLikes());
    response.put("totalViews", stats.getTotalViews());
    response.put("followingCount", stats.getFollowingCount());
    response.put("followerCount", stats.getFollowerCount());

    return ResponseEntity.ok(response);
  }

  @Operation(summary = "搜索用户")
  @GetMapping("/search")
  // 按用户名或昵称模糊搜索用户，供关注、私聊和邀请等场景复用。
  public ResponseEntity<java.util.List<Map<String, Object>>> searchUsers(
      @Parameter(description = "关键字") @RequestParam String keyword) {
    if (keyword == null || keyword.isBlank()) {
      return ResponseEntity.ok(java.util.List.of());
    }

    com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<User> qw = new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<>();
    qw.and(w -> w.like("username", keyword).or().like("nickname", keyword))
        .eq("is_deleted", 0)
        .last("LIMIT 20");

    java.util.List<User> list = userMapper.selectList(qw);
    java.util.List<Map<String, Object>> result = list.stream().map(u -> {
      Map<String, Object> map = new HashMap<>();
      map.put("id", u.getId());
      map.put("username", u.getUsername());
      map.put("nickname", u.getNickname());
      map.put("avatar", u.getAvatar());
      return map;
    }).collect(java.util.stream.Collectors.toList());

    return ResponseEntity.ok(result);
  }

  // 关注/粉丝列表接口统一由 SocialController 提供，避免与此处重复映射
}
