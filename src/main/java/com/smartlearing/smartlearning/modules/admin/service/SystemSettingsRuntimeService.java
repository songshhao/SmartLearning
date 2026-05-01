package com.smartlearing.smartlearning.modules.admin.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartlearing.smartlearning.modules.admin.dao.SystemConfigMapper;
import com.smartlearing.smartlearning.modules.admin.entity.SystemConfig;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class SystemSettingsRuntimeService {

  private static final String CONFIG_GROUP_SYSTEM_SETTINGS = "system_settings";
  private static final TypeReference<List<String>> STRING_LIST_TYPE = new TypeReference<>() {
  };

  private final SystemConfigMapper systemConfigMapper;
  private final ObjectMapper objectMapper;

  public SystemSettingsRuntimeService(SystemConfigMapper systemConfigMapper, ObjectMapper objectMapper) {
    this.systemConfigMapper = systemConfigMapper;
    this.objectMapper = objectMapper;
  }

  public RuntimeSettings resolve() {
    QueryWrapper<SystemConfig> query = new QueryWrapper<>();
    query.eq("config_group", CONFIG_GROUP_SYSTEM_SETTINGS).orderByAsc("id");

    List<SystemConfig> configs = systemConfigMapper.selectList(query);
    Map<String, Object> merged = new LinkedHashMap<>(defaultSettings());
    if (configs != null) {
      for (SystemConfig config : configs) {
        if (config == null || isBlank(config.getConfigKey())) {
          continue;
        }
        merged.put(config.getConfigKey(), parseConfigValue(config.getConfigValue(), config.getValueType()));
      }
    }

    return new RuntimeSettings(
        stringValue(merged.get("siteName"), "智学 AI 社区"),
        stringValue(merged.get("siteSlogan"), "让学习、创作与协作在同一条工作流里完成闭环。"),
        normalizeRegistrationMode(stringValue(merged.get("registrationMode"), "open")),
        Math.max(0, Math.min(100, toIntValue(merged.get("autoReviewThreshold"), 78))),
        Math.max(10, toIntValue(merged.get("uploadLimitMb"), 512)),
        toBooleanValue(merged.get("allowComment"), true),
        toBooleanValue(merged.get("emailNotify"), true),
        toBooleanValue(merged.get("messageNotify"), true),
        toBooleanValue(merged.get("maintenanceMode"), false),
        normalizeStringList(merged.get("auditKeywords"))
    );
  }

  private Map<String, Object> defaultSettings() {
    Map<String, Object> settings = new LinkedHashMap<>();
    settings.put("siteName", "智学 AI 社区");
    settings.put("siteSlogan", "让学习、创作与协作在同一条工作流里完成闭环。");
    settings.put("registrationMode", "open");
    settings.put("autoReviewThreshold", 78);
    settings.put("uploadLimitMb", 512);
    settings.put("allowComment", true);
    settings.put("emailNotify", true);
    settings.put("messageNotify", true);
    settings.put("maintenanceMode", false);
    settings.put("auditKeywords", List.of("广告导流", "辱骂攻击", "违规课程售卖"));
    return settings;
  }

  private Object parseConfigValue(String configValue, String valueType) {
    if ("boolean".equalsIgnoreCase(valueType)) {
      return toBooleanValue(configValue, false);
    }
    if ("number".equalsIgnoreCase(valueType)) {
      return toIntValue(configValue, 0);
    }
    if ("json".equalsIgnoreCase(valueType)) {
      return readJsonList(configValue);
    }
    return safeText(configValue);
  }

  private List<String> readJsonList(String value) {
    if (isBlank(value)) {
      return Collections.emptyList();
    }
    try {
      List<String> parsed = objectMapper.readValue(value, STRING_LIST_TYPE);
      return parsed == null ? Collections.emptyList() : parsed.stream().map(this::safeText).filter(item -> !item.isBlank()).toList();
    } catch (Exception ignored) {
      return Collections.emptyList();
    }
  }

  private List<String> normalizeStringList(Object value) {
    if (value instanceof List<?> list) {
      return list.stream()
          .map(item -> safeText(item == null ? "" : String.valueOf(item)))
          .filter(item -> !item.isBlank())
          .toList();
    }
    if (value instanceof String text) {
      String normalized = text.trim();
      if (normalized.isEmpty()) {
        return Collections.emptyList();
      }
      return List.of(normalized);
    }
    return Collections.emptyList();
  }

  private int toIntValue(Object value, int fallback) {
    if (value instanceof Number number) {
      return number.intValue();
    }
    if (value instanceof String text) {
      try {
        return Integer.parseInt(text.trim());
      } catch (Exception ignored) {
        return fallback;
      }
    }
    return fallback;
  }

  private boolean toBooleanValue(Object value, boolean fallback) {
    if (value instanceof Boolean bool) {
      return bool;
    }
    if (value instanceof Number number) {
      return number.intValue() != 0;
    }
    if (value instanceof String text) {
      String normalized = text.trim().toLowerCase();
      if ("true".equals(normalized) || "1".equals(normalized) || "yes".equals(normalized) || "enabled".equals(normalized)) {
        return true;
      }
      if ("false".equals(normalized) || "0".equals(normalized) || "no".equals(normalized) || "disabled".equals(normalized)) {
        return false;
      }
    }
    return fallback;
  }

  private String stringValue(Object value, String fallback) {
    if (value == null) {
      return fallback;
    }
    String text = String.valueOf(value).trim();
    return text.isEmpty() ? fallback : text;
  }

  private String normalizeRegistrationMode(String value) {
    String mode = stringValue(value, "open");
    if ("invite".equalsIgnoreCase(mode) || "closed".equalsIgnoreCase(mode)) {
      return mode.toLowerCase();
    }
    return "open";
  }

  private String safeText(String value) {
    return value == null ? "" : value.trim();
  }

  private boolean isBlank(String value) {
    return value == null || value.trim().isEmpty();
  }

  public record RuntimeSettings(
      String siteName,
      String siteSlogan,
      String registrationMode,
      int autoReviewThreshold,
      int uploadLimitMb,
      boolean allowComment,
      boolean emailNotify,
      boolean messageNotify,
      boolean maintenanceMode,
      List<String> auditKeywords) {
  }
}
