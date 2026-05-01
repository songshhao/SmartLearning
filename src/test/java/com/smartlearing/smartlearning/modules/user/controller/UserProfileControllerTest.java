package com.smartlearing.smartlearning.modules.user.controller;

import com.smartlearing.smartlearning.modules.user.dao.UserMapper;
import com.smartlearing.smartlearning.modules.user.service.LearningPlanService;
import com.smartlearing.smartlearning.modules.user.service.UserProfileService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class UserProfileControllerTest {

  private UserProfileService userProfileService;
  private UserProfileController controller;

  @BeforeEach
  void setUp() {
    userProfileService = mock(UserProfileService.class);
    UserMapper userMapper = mock(UserMapper.class);
    LearningPlanService learningPlanService = mock(LearningPlanService.class);
    controller = new UserProfileController(userProfileService, userMapper, learningPlanService);
  }

  @Test
  void productivityOverviewReturnsPlannerAndToolkitPayload() {
    Authentication authentication = new UsernamePasswordAuthenticationToken("12", null);
    when(userProfileService.getProductivityOverview("12")).thenReturn(Map.of(
        "planner", Map.of(
            "suggestedTopic", "软件工程",
            "quickStats", List.of(Map.of("label", "本周阅读", "value", "3 篇"))
        ),
        "toolkit", Map.of(
            "tools", List.of(Map.of("id", "study-card", "title", "学习卡片生成"))
        )
    ));

    Map<String, Object> result = controller.productivityOverview(authentication);

    assertEquals("软件工程", ((Map<?, ?>) result.get("planner")).get("suggestedTopic"));
    assertEquals("study-card", ((Map<?, ?>) ((List<?>) ((Map<?, ?>) result.get("toolkit")).get("tools")).get(0)).get("id"));
  }
}

