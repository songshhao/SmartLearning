package com.smartlearing.smartlearning.modules.auth.controller;

import com.smartlearing.smartlearning.modules.admin.service.SystemSettingsRuntimeService;
import com.smartlearing.smartlearning.modules.auth.param.CodeLoginRequest;
import com.smartlearing.smartlearning.modules.auth.param.RegisterByCodeRequest;
import com.smartlearing.smartlearning.modules.auth.service.AuthService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AuthControllerRegistrationModeTest {

  private AuthService authService;
  private SystemSettingsRuntimeService systemSettingsRuntimeService;
  private com.smartlearing.smartlearning.modules.user.dao.UserMapper userMapper;
  private AuthController controller;

  @BeforeEach
  void setUp() {
    authService = mock(AuthService.class);
    systemSettingsRuntimeService = mock(SystemSettingsRuntimeService.class);
    userMapper = mock(com.smartlearing.smartlearning.modules.user.dao.UserMapper.class);
    controller = new AuthController(authService, systemSettingsRuntimeService, userMapper);
  }

  @Test
  void registerByCodePrecheckIsBlockedWhenRegistrationClosed() {
    when(systemSettingsRuntimeService.resolve()).thenReturn(new SystemSettingsRuntimeService.RuntimeSettings(
        "智学 AI 社区", "让学习、创作与协作在同一条工作流里完成闭环。", "closed", 78, 512, true, true, true, false, java.util.List.of()
    ));

    CodeLoginRequest request = new CodeLoginRequest();
    writeField(request, "account", "user@qq.com");
    writeField(request, "code", "123456");

    IllegalArgumentException error = assertThrows(IllegalArgumentException.class, () -> controller.registerByCode(request));
    org.junit.jupiter.api.Assertions.assertEquals("当前站点已关闭注册", error.getMessage());
  }

  @Test
  void registerWithCodeIsBlockedWhenRegistrationInviteOnly() {
    when(systemSettingsRuntimeService.resolve()).thenReturn(new SystemSettingsRuntimeService.RuntimeSettings(
        "智学 AI 社区", "让学习、创作与协作在同一条工作流里完成闭环。", "invite", 78, 512, true, true, true, false, java.util.List.of()
    ));

    RegisterByCodeRequest request = new RegisterByCodeRequest();
    writeField(request, "account", "user@qq.com");
    writeField(request, "code", "123456");
    writeField(request, "nickname", "学习者");
    writeField(request, "password", "Aa123456!");

    IllegalArgumentException error = assertThrows(IllegalArgumentException.class, () -> controller.registerWithCode(request));
    org.junit.jupiter.api.Assertions.assertEquals("当前站点为邀请制注册，暂未开放自助注册", error.getMessage());
  }

  private void writeField(Object target, String fieldName, Object value) {
    try {
      Field field = target.getClass().getDeclaredField(fieldName);
      field.setAccessible(true);
      field.set(target, value);
    } catch (Exception exception) {
      throw new RuntimeException(exception);
    }
  }
}
