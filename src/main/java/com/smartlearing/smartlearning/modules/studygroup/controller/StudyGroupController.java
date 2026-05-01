package com.smartlearing.smartlearning.modules.studygroup.controller;

import com.smartlearing.smartlearning.modules.studygroup.service.StudyGroupService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/study-group")
public class StudyGroupController {

  private final StudyGroupService studyGroupService;

  public StudyGroupController(StudyGroupService studyGroupService) {
    this.studyGroupService = studyGroupService;
  }

  @PreAuthorize("isAuthenticated()")
  @GetMapping("/list")
  public List<Map<String, Object>> list(Authentication authentication) {
    return studyGroupService.listPublicGroups(resolveUserId(authentication));
  }

  @PreAuthorize("isAuthenticated()")
  @GetMapping("/{groupId}/detail")
  public Map<String, Object> detail(@PathVariable Long groupId, Authentication authentication) {
    return studyGroupService.getGroupDetail(resolveUserId(authentication), groupId);
  }

  @PreAuthorize("isAuthenticated()")
  @PostMapping("/{groupId}/join")
  public Map<String, Object> join(@PathVariable Long groupId, Authentication authentication) {
    return studyGroupService.joinGroup(resolveUserId(authentication), groupId);
  }

  @PreAuthorize("isAuthenticated()")
  @PostMapping("/{groupId}/members/{userId}/remove")
  public Map<String, Object> removeMember(
      @PathVariable Long groupId,
      @PathVariable Long userId,
      Authentication authentication) {
    return studyGroupService.removeMember(resolveUserId(authentication), groupId, userId);
  }

  @PreAuthorize("isAuthenticated()")
  @PostMapping("/{groupId}/members/{userId}/invite")
  public Map<String, Object> inviteMember(
      @PathVariable Long groupId,
      @PathVariable Long userId,
      Authentication authentication) {
    return studyGroupService.inviteMember(resolveUserId(authentication), groupId, userId);
  }

  private Long resolveUserId(Authentication authentication) {
    if (authentication == null || authentication.getName() == null) {
      throw new IllegalArgumentException("未登录用户无法访问学习小组");
    }
    return Long.parseLong(authentication.getName());
  }
}
