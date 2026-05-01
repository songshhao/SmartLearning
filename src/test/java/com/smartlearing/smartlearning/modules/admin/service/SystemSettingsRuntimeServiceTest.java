package com.smartlearing.smartlearning.modules.admin.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartlearing.smartlearning.modules.admin.dao.SystemConfigMapper;
import com.smartlearing.smartlearning.modules.admin.entity.SystemConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SystemSettingsRuntimeServiceTest {

  private SystemConfigMapper systemConfigMapper;
  private SystemSettingsRuntimeService runtimeService;

  @BeforeEach
  void setUp() {
    systemConfigMapper = mock(SystemConfigMapper.class);
    runtimeService = new SystemSettingsRuntimeService(systemConfigMapper, new ObjectMapper());
  }

  @Test
  void resolveFallsBackToDefaultsWhenNoConfigExists() {
    when(systemConfigMapper.selectList(org.mockito.ArgumentMatchers.any())).thenReturn(List.of());

    SystemSettingsRuntimeService.RuntimeSettings settings = runtimeService.resolve();

    assertEquals("智学 AI 社区", settings.siteName());
    assertEquals("让学习、创作与协作在同一条工作流里完成闭环。", settings.siteSlogan());
    assertEquals("open", settings.registrationMode());
    assertEquals(78, settings.autoReviewThreshold());
    assertEquals(512, settings.uploadLimitMb());
    assertTrue(settings.allowComment());
    assertTrue(settings.emailNotify());
    assertTrue(settings.messageNotify());
    assertFalse(settings.maintenanceMode());
    assertEquals(List.of("广告导流", "辱骂攻击", "违规课程售卖"), settings.auditKeywords());
  }

  @Test
  void resolveReadsStoredValuesFromSystemConfig() {
    SystemConfig siteSlogan = new SystemConfig();
    siteSlogan.setConfigKey("siteSlogan");
    siteSlogan.setValueType("string");
    siteSlogan.setConfigValue("把学习热情沉淀成长期作品。");

    SystemConfig registration = new SystemConfig();
    registration.setConfigKey("registrationMode");
    registration.setValueType("string");
    registration.setConfigValue("closed");

    SystemConfig comment = new SystemConfig();
    comment.setConfigKey("allowComment");
    comment.setValueType("boolean");
    comment.setConfigValue("false");

    SystemConfig upload = new SystemConfig();
    upload.setConfigKey("uploadLimitMb");
    upload.setValueType("number");
    upload.setConfigValue("64");

    SystemConfig autoReviewThreshold = new SystemConfig();
    autoReviewThreshold.setConfigKey("autoReviewThreshold");
    autoReviewThreshold.setValueType("number");
    autoReviewThreshold.setConfigValue("88");

    SystemConfig messageNotify = new SystemConfig();
    messageNotify.setConfigKey("messageNotify");
    messageNotify.setValueType("boolean");
    messageNotify.setConfigValue("false");

    SystemConfig auditKeywords = new SystemConfig();
    auditKeywords.setConfigKey("auditKeywords");
    auditKeywords.setValueType("json");
    auditKeywords.setConfigValue("[\"广告导流\",\"违规课程售卖\"]");

    when(systemConfigMapper.selectList(org.mockito.ArgumentMatchers.any()))
        .thenReturn(List.of(siteSlogan, registration, comment, upload, autoReviewThreshold, messageNotify, auditKeywords));

    SystemSettingsRuntimeService.RuntimeSettings settings = runtimeService.resolve();

    assertEquals("把学习热情沉淀成长期作品。", settings.siteSlogan());
    assertEquals("closed", settings.registrationMode());
    assertEquals(88, settings.autoReviewThreshold());
    assertEquals(64, settings.uploadLimitMb());
    assertFalse(settings.allowComment());
    assertFalse(settings.messageNotify());
    assertEquals(List.of("广告导流", "违规课程售卖"), settings.auditKeywords());
  }
}
