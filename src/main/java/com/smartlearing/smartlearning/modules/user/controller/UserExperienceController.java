package com.smartlearing.smartlearning.modules.user.controller;

import com.smartlearing.smartlearning.modules.user.service.UserExperienceService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/user")
public class UserExperienceController {

  private final UserExperienceService userExperienceService;

  public UserExperienceController(UserExperienceService userExperienceService) {
    this.userExperienceService = userExperienceService;
  }

  @GetMapping("/home/overview")
  public Map<String, Object> homeOverview(Authentication authentication) {
    Long viewerId = 0L;
    if (authentication != null) {
      try {
        viewerId = Long.parseLong(authentication.getName());
      } catch (NumberFormatException ignored) {
        viewerId = 0L;
      }
    }
    return userExperienceService.buildHomeOverview(viewerId);
  }

  @PreAuthorize("isAuthenticated()")
  @GetMapping("/me/space")
  public Map<String, Object> mySpace(Authentication authentication) {
    return userExperienceService.buildMySpace(Long.parseLong(authentication.getName()));
  }

  @PreAuthorize("isAuthenticated()")
  @GetMapping("/me/space-content")
  public Map<String, Object> mySpaceContent(Authentication authentication,
      @RequestParam(defaultValue = "articles") String tab,
      @RequestParam(defaultValue = "1") Integer page,
      @RequestParam(defaultValue = "6") Integer size) {
    return userExperienceService.buildMySpaceContent(
        Long.parseLong(authentication.getName()),
        tab,
        page,
        size
    );
  }

  @PreAuthorize("isAuthenticated()")
  @GetMapping("/me/settings-overview")
  public Map<String, Object> settingsOverview(Authentication authentication) {
    return userExperienceService.buildProfileSettingsOverview(Long.parseLong(authentication.getName()));
  }

  @GetMapping("/{userId}/showcase")
  public Map<String, Object> showcase(@PathVariable Long userId, Authentication authentication) {
    Long viewerId = 0L;
    if (authentication != null) {
      try {
        viewerId = Long.parseLong(authentication.getName());
      } catch (NumberFormatException ignored) {
        viewerId = 0L;
      }
    }
    return userExperienceService.buildUserShowcase(userId, viewerId);
  }
}
