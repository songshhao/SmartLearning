package com.smartlearing.smartlearning.modules.user.controller;
import com.smartlearing.smartlearning.modules.user.service.LearningPlanService;
import com.smartlearing.smartlearning.modules.user.service.UserProfileService;

import com.smartlearing.smartlearning.modules.user.param.LearningPlanRequest;
import com.smartlearing.smartlearning.modules.user.param.QuizBuilderRequest;
import com.smartlearing.smartlearning.modules.user.param.StudyCardRequest;
import com.smartlearing.smartlearning.modules.user.param.UserProfileUpdateRequest;
import com.smartlearing.smartlearning.modules.user.param.WeeklyPlanRefineRequest;
import com.smartlearing.smartlearning.modules.user.entity.User;
import com.smartlearing.smartlearning.modules.user.dao.UserMapper;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
/**
 * 文件说明：用户模块控制器，负责该模块的接口入口与请求编排。
 */

@RestController
@RequestMapping("/api/user/profile")
public class UserProfileController {

  private final UserProfileService profileService;
  private final UserMapper userMapper;
  private final LearningPlanService learningPlanService;

  public UserProfileController(UserProfileService profileService,
      UserMapper userMapper,
      LearningPlanService learningPlanService) {
    this.profileService = profileService;
    this.userMapper = userMapper;
    this.learningPlanService = learningPlanService;
  }

  @PreAuthorize("isAuthenticated()")
  @PostMapping("/update-username")
  // 修改当前登录用户的智学账号，并复用资料服务里的校验规则。
  public Map<String, Object> updateUsername(Authentication auth, @RequestParam String username) {
    profileService.updateUsername(auth.getName(), username);
    Map<String, Object> resp = new HashMap<>();
    resp.put("ok", true);
    return resp;
  }

  @PreAuthorize("isAuthenticated()")
  @PostMapping("/update-nickname")
  // 修改当前登录用户昵称，成功后仅返回统一的 ok 标记。
  public Map<String, Object> updateNickname(Authentication auth, @RequestParam String nickname) {
    profileService.updateNickname(auth.getName(), nickname);
    Map<String, Object> resp = new HashMap<>();
    resp.put("ok", true);
    return resp;
  }

  @PreAuthorize("isAuthenticated()")
  @PostMapping("/update")
  // 批量更新个人资料页可编辑字段，如头像、简介、地区和学校信息。
  public Map<String, Object> updateProfile(Authentication auth, @RequestBody UserProfileUpdateRequest req) {
    profileService.updateEditableProfile(auth.getName(), req);
    Map<String, Object> resp = new HashMap<>();
    resp.put("ok", true);
    return resp;
  }

  @GetMapping("/basic")
  // 批量查询用户基础资料，主要给消息、评论等轻量展示场景使用。
  public List<Map<String, Object>> getBasic(@RequestParam String ids) {
    if (ids == null || ids.isBlank()) {
      return Collections.emptyList();
    }

    String[] parts = ids.split(",");
    List<Long> idList = new ArrayList<>();
    for (String part : parts) {
      try {
        idList.add(Long.parseLong(part.trim()));
      } catch (NumberFormatException ignored) {
      }
    }

    if (idList.isEmpty()) {
      return Collections.emptyList();
    }

    List<User> users = userMapper.selectBatchIds(idList);
    List<Map<String, Object>> out = new ArrayList<>();
    if (users != null) {
      for (User user : users) {
        Map<String, Object> m = new HashMap<>();
        m.put("id", user.getId());
        m.put("nickname", user.getNickname());
        m.put("avatar", user.getAvatar());
        out.add(m);
      }
    }
    return out;
  }

  @PreAuthorize("isAuthenticated()")
  @GetMapping("/weekly-report")
  // 读取当前登录用户的周学习报告摘要，供个人中心展示学习表现。
  public Map<String, Object> getWeeklyReport(Authentication auth) {
    return profileService.getWeeklyReport(auth.getName());
  }

  @PreAuthorize("isAuthenticated()")
  @GetMapping("/productivity-overview")
  // 聚合学习路径页与 AI 工具箱页所需的真实概览数据。
  public Map<String, Object> productivityOverview(Authentication auth) {
    return profileService.getProductivityOverview(auth.getName());
  }

  @PreAuthorize("isAuthenticated()")
  @PostMapping("/learning-plan")
  // 调用 AI 学习计划服务，根据专业方向生成阶段化学习路线。
  public Map<String, Object> generateLearningPlan(@RequestBody LearningPlanRequest req) {
    if (req == null) {
      throw new IllegalArgumentException("Request body is required");
    }
    return learningPlanService.generateLearningPlan(req.getMajor());
  }

  @PreAuthorize("isAuthenticated()")
  @PostMapping("/study-card")
  // 调用 AI 生成学习卡片，把标题与正文整理成便于记忆的结构化内容。
  public Map<String, Object> generateStudyCard(@RequestBody StudyCardRequest req) {
    if (req == null) {
      throw new IllegalArgumentException("Request body is required");
    }
    return learningPlanService.generateStudyCard(req.getTitle(), req.getContent());
  }

  @PreAuthorize("isAuthenticated()")
  @PostMapping("/quiz-builder")
  // 调用 AI 生成练习题、答案与解析，帮助用户自测学习效果。
  public Map<String, Object> generateQuiz(@RequestBody QuizBuilderRequest req) {
    if (req == null) {
      throw new IllegalArgumentException("Request body is required");
    }
    return learningPlanService.generateQuiz(req.getTitle(), req.getContent(), req.getQuestionCount());
  }

  @PreAuthorize("isAuthenticated()")
  @PostMapping("/weekly-plan-refine")
  // 根据目标、上下文与每日时长生成一周执行计划。
  public Map<String, Object> generateWeeklyPlan(@RequestBody WeeklyPlanRefineRequest req) {
    if (req == null) {
      throw new IllegalArgumentException("Request body is required");
    }
    return learningPlanService.generateWeeklyPlan(req.getTitle(), req.getGoal(), req.getContext(), req.getDailyMinutes());
  }
}
