package com.smartlearing.smartlearning.modules.admin.controller;

import com.smartlearing.smartlearning.modules.admin.service.SystemSettingsRuntimeService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SystemPublicControllerTest {

  private SystemSettingsRuntimeService systemSettingsRuntimeService;
  private SystemPublicController controller;

  @BeforeEach
  void setUp() {
    systemSettingsRuntimeService = mock(SystemSettingsRuntimeService.class);
    controller = new SystemPublicController(systemSettingsRuntimeService);
  }

  @Test
  void publicSettingsExposeSiteNameAndSlogan() {
    when(systemSettingsRuntimeService.resolve()).thenReturn(new SystemSettingsRuntimeService.RuntimeSettings(
        "智学 AI 社区",
        "把学习热情沉淀成长期作品。",
        "open",
        78,
        512,
        true,
        true,
        true,
        false,
        List.of()
    ));

    Map<String, Object> result = controller.publicSettings();

    assertEquals("智学 AI 社区", result.get("siteName"));
    assertEquals("把学习热情沉淀成长期作品。", result.get("siteSlogan"));
  }
}
