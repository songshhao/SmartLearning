package com.smartlearing.smartlearning.modules.moderation.service.impl;

import com.smartlearing.smartlearning.modules.moderation.service.ModerationService;

import com.smartlearing.smartlearning.modules.user.entity.Role;
import com.smartlearing.smartlearning.modules.user.dao.RoleMapper;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.List;

/**
 * 文件说明：Moderation 服务实现，落地 内容审核模块的核心业务逻辑。
 */
@Service
public class ModerationServiceImpl implements ModerationService {

  private final RoleMapper roleMapper;
  public ModerationServiceImpl(RoleMapper roleMapper) {
    this.roleMapper = roleMapper;
  }

  /**
   * 返回 true 表示“可直接发布”；false 表示“需人工审核”（保持草稿）
   */
  // 根据用户角色和内容情况判断文章是否可直接发布。
public boolean shouldPublish(Long userId, String title, String content) {
    if (userId == null)
      return false;
    // 高信誉：ADMIN 角色直发
    List<Role> roles = roleMapper.findByUserId(userId);
    if (roles != null) {
      for (Role r : roles) {
        if ("ADMIN".equalsIgnoreCase(r.getCode())) {
          return true;
        }
      }
    }
    // 简单高风险词检测（可替换为 AI 审核）
    List<String> riskWords = Arrays.asList("违规", "违法", "辱骂", "恐怖", "涉黄");
    String text = (title == null ? "" : title) + "\n" + (content == null ? "" : content);
    for (String w : riskWords) {
      if (text.contains(w)) {
        return false; // 高风险：需要人工
      }
    }
    // 默认低风险：直接发布
    return true;
  }
}
