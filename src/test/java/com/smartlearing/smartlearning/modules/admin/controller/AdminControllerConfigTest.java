package com.smartlearing.smartlearning.modules.admin.controller;

import com.smartlearing.smartlearning.modules.admin.service.AdminService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AdminControllerConfigTest {

  private AdminService adminService;
  private AdminController controller;

  @BeforeEach
  void setUp() {
    adminService = mock(AdminService.class);
    controller = new AdminController(adminService);
  }

  @Test
  void aiConfigReturnsGlobalConfig() {
    when(adminService.adminAiConfig()).thenReturn(Map.of(
        "id", 1L,
        "modelName", "智学写作增强模型",
        "modelCode", "smartlearning-writer-v1",
        "enabled", true
    ));

    Map<String, Object> result = controller.aiConfig();

    assertEquals(1L, result.get("id"));
    assertEquals("智学写作增强模型", result.get("modelName"));
  }

  @Test
  void updateAiConfigReturnsSavedPayload() {
    Map<String, Object> request = Map.of(
        "modelName", "智学情绪分析模型",
        "modelCode", "smartlearning-emotion-v1",
        "enabled", true
    );

    when(adminService.updateAiConfig(request)).thenReturn(Map.of(
        "ok", true,
        "id", 2L,
        "modelCode", "smartlearning-emotion-v1"
    ));

    Map<String, Object> result = controller.updateAiConfig(request);

    assertEquals(true, result.get("ok"));
    assertEquals("smartlearning-emotion-v1", result.get("modelCode"));
  }

  @Test
  void testAiConfigReturnsProbeResult() {
    Map<String, Object> request = Map.of(
        "modelName", "硅基流动主模型",
        "modelCode", "Pro/zai-org/GLM-4.7",
        "endpoint", "https://api.siliconflow.cn/v1",
        "apiKey", "sk-test"
    );

    when(adminService.testAiConfig(request)).thenReturn(Map.of(
        "ok", true,
        "message", "AI 配置测试通过，当前模型可正常响应。",
        "replyPreview", "配置测试成功"
    ));

    Map<String, Object> result = controller.testAiConfig(request);

    assertEquals(true, result.get("ok"));
    assertEquals("配置测试成功", result.get("replyPreview"));
  }

  @Test
  void systemSettingsReturnsCurrentSnapshot() {
    when(adminService.adminSystemSettings()).thenReturn(Map.of(
        "siteName", "智学 AI 社区",
        "registrationMode", "open",
        "maintenanceMode", false
    ));

    Map<String, Object> result = controller.systemSettings();

    assertEquals("智学 AI 社区", result.get("siteName"));
    assertEquals("open", result.get("registrationMode"));
  }

  @Test
  void updateSystemSettingsReturnsSavedSnapshot() {
    Map<String, Object> request = Map.of(
        "siteName", "智学 AI 社区",
        "autoReviewThreshold", 78,
        "maintenanceMode", false
    );

    when(adminService.updateSystemSettings(request)).thenReturn(Map.of(
        "ok", true,
        "siteName", "智学 AI 社区",
        "autoReviewThreshold", 78
    ));

    Map<String, Object> result = controller.updateSystemSettings(request);

    assertEquals(true, result.get("ok"));
    assertEquals(78, result.get("autoReviewThreshold"));
  }

  @Test
  void systemLogsEndpointIsExposed() throws Exception {
    Method serviceMethod = AdminService.class.getMethod("adminSystemLogs");
    Method controllerMethod = AdminController.class.getMethod("systemLogs");

    assertNotNull(serviceMethod);
    assertNotNull(controllerMethod);
  }
}
