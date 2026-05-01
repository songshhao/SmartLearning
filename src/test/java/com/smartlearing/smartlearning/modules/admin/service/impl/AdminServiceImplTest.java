package com.smartlearing.smartlearning.modules.admin.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartlearing.smartlearning.config.AdminActiveUserProperties;
import com.smartlearing.smartlearning.modules.admin.dao.SystemConfigMapper;
import com.smartlearing.smartlearning.modules.admin.entity.SystemConfig;
import com.smartlearing.smartlearning.modules.admin.service.AdminRealtimeService;
import com.smartlearing.smartlearning.modules.article.service.ArticleService;
import com.smartlearing.smartlearning.modules.comment.dao.CommentMapper;
import com.smartlearing.smartlearning.modules.notification.service.NotificationService;
import com.smartlearing.smartlearning.modules.tag.dao.ArticleTagMapper;
import com.smartlearing.smartlearning.modules.tag.dao.TagMapper;
import com.smartlearing.smartlearning.modules.user.dao.RoleMapper;
import com.smartlearing.smartlearning.modules.user.dao.UserMapper;
import com.smartlearing.smartlearning.modules.user.entity.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AdminServiceImplTest {

  private SystemConfigMapper systemConfigMapper;
  private UserMapper userMapper;
  private RoleMapper roleMapper;
  private PasswordEncoder passwordEncoder;
  private AdminServiceImpl adminService;

  @BeforeEach
  void setUp() {
    systemConfigMapper = mock(SystemConfigMapper.class);
    userMapper = mock(UserMapper.class);
    roleMapper = mock(RoleMapper.class);
    passwordEncoder = mock(PasswordEncoder.class);

    adminService = new AdminServiceImpl(
        mock(ArticleService.class),
        mock(CommentMapper.class),
        mock(TagMapper.class),
        mock(ArticleTagMapper.class),
        userMapper,
        roleMapper,
        mock(NotificationService.class),
        mock(AdminRealtimeService.class),
        new AdminActiveUserProperties(),
        systemConfigMapper,
        new ObjectMapper(),
        passwordEncoder
    );
  }

  @Test
  void updateAiConfigKeepsGlobalConfigKeyWhenSaving() {
    SystemConfig existing = new SystemConfig();
    existing.setId(9L);
    existing.setConfigGroup("ai_model");
    existing.setConfigKey("smartlearning-writer-v1");
    existing.setConfigName("旧配置");
    existing.setValueType("json");
    existing.setStatus("enabled");
    existing.setConfigValue("{\"providerName\":\"OpenAI Compatible\",\"modelName\":\"旧配置\",\"modelCode\":\"smartlearning-writer-v1\",\"endpoint\":\"https://api.siliconflow.cn/v1\",\"enabled\":true}");

    when(systemConfigMapper.selectList(any())).thenReturn(List.of(existing));
    when(systemConfigMapper.updateById(any(SystemConfig.class))).thenReturn(1);

    Map<String, Object> result = adminService.updateAiConfig(Map.of(
        "providerName", "OpenAI Compatible",
        "modelName", "新的统一配置",
        "modelCode", "Pro/zai-org/GLM-4.7",
        "endpoint", "https://api.siliconflow.cn/v1",
        "enabled", true
    ));

    assertTrue(Boolean.TRUE.equals(result.get("ok")));
    assertEquals("Pro/zai-org/GLM-4.7", result.get("modelCode"));
    verify(systemConfigMapper).updateById(any(SystemConfig.class));
    assertEquals("global-ai-config", existing.getConfigKey());
  }

  @Test
  void resetUserPasswordUpdatesStoredPasswordToFixedDefault() {
    User user = new User();
    user.setId(7L);
    user.setStatus(1);
    user.setIsDeleted(0);
    when(userMapper.selectById(7L)).thenReturn(user);
    when(roleMapper.findByUserId(7L)).thenReturn(List.of());
    when(passwordEncoder.encode("Aa123456!")).thenReturn("encoded-default-password");
    when(userMapper.updateById(any(User.class))).thenReturn(1);

    Map<String, Object> result = adminService.resetUserPassword(7L);

    assertTrue(Boolean.TRUE.equals(result.get("ok")));
    assertEquals("Aa123456!", result.get("defaultPassword"));
    verify(passwordEncoder).encode("Aa123456!");
    verify(userMapper).updateById(any(User.class));
  }
}
