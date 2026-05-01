package com.smartlearing.smartlearning.modules.user.controller;

import com.smartlearing.smartlearning.modules.user.service.UserExperienceService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class UserExperienceControllerTest {

  private UserExperienceService userExperienceService;
  private UserExperienceController controller;

  @BeforeEach
  void setUp() {
    userExperienceService = mock(UserExperienceService.class);
    controller = new UserExperienceController(userExperienceService);
  }

  @Test
  void homeOverviewReturnsHeroAndTopics() {
    when(userExperienceService.buildHomeOverview(0L)).thenReturn(Map.of(
        "hero", Map.of("title", "探索AI新纪元"),
        "recommendedContents", List.of(Map.of("id", 1L)),
        "trendingTopics", List.of(Map.of("label", "#Sora 视频创作大赛"))
    ));

    Map<String, Object> result = controller.homeOverview(null);

    assertEquals("探索AI新纪元", ((Map<?, ?>) result.get("hero")).get("title"));
    assertEquals(1L, ((Map<?, ?>) ((List<?>) result.get("recommendedContents")).get(0)).get("id"));
  }

  @Test
  void homeOverviewPassesViewerIdToService() {
    Authentication authentication = new UsernamePasswordAuthenticationToken("12", null);
    when(userExperienceService.buildHomeOverview(12L)).thenReturn(Map.of(
        "hero", Map.of("title", "首页")
    ));

    Map<String, Object> result = controller.homeOverview(authentication);

    assertEquals("首页", ((Map<?, ?>) result.get("hero")).get("title"));
  }

  @Test
  void mySpaceReturnsProfileAndSections() {
    Authentication authentication = new UsernamePasswordAuthenticationToken("7", null);
    when(userExperienceService.buildMySpace(7L)).thenReturn(Map.of(
        "profile", Map.of("nickname", "智学体验官"),
        "tabs", List.of(Map.of("key", "articles"))
    ));

    Map<String, Object> result = controller.mySpace(authentication);

    assertEquals("智学体验官", ((Map<?, ?>) result.get("profile")).get("nickname"));
    assertEquals("articles", ((Map<?, ?>) ((List<?>) result.get("tabs")).get(0)).get("key"));
  }

  @Test
  void showcaseReturnsPublicShelf() {
    when(userExperienceService.buildUserShowcase(9L, 0L)).thenReturn(Map.of(
        "profile", Map.of("nickname", "创作观察员 09"),
        "tabs", List.of(Map.of("key", "works"))
    ));

    Map<String, Object> result = controller.showcase(9L, null);

    assertEquals("创作观察员 09", ((Map<?, ?>) result.get("profile")).get("nickname"));
    assertEquals("works", ((Map<?, ?>) ((List<?>) result.get("tabs")).get(0)).get("key"));
  }
}
