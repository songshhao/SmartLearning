package com.smartlearing.smartlearning.modules.ai.service;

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
public class AiModelRuntimeConfigService {

    private static final String CONFIG_GROUP_AI_MODEL = "ai_model";
    private static final String CONFIG_REQUIRED_MESSAGE = "请先在后台完成 AI 模型配置";
    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {
    };

    private final SystemConfigMapper systemConfigMapper;
    private final ObjectMapper objectMapper;

    public AiModelRuntimeConfigService(SystemConfigMapper systemConfigMapper, ObjectMapper objectMapper) {
        this.systemConfigMapper = systemConfigMapper;
        this.objectMapper = objectMapper;
    }

    public RuntimeConfig resolve(RuntimeConfig fallback) {
        QueryWrapper<SystemConfig> query = new QueryWrapper<>();
        query.eq("config_group", CONFIG_GROUP_AI_MODEL).orderByAsc("id");

        List<SystemConfig> configs = systemConfigMapper.selectList(query);
        if (configs == null || configs.isEmpty()) {
            return fallback;
        }

        Map<String, Object> selected = selectActivePayload(configs);
        if (selected.isEmpty()) {
            return fallback;
        }

        return new RuntimeConfig(
                stringValue(selected.get("providerName"), fallback.providerName()),
                stringValue(selected.get("websiteUrl"), fallback.websiteUrl()),
                normalizeBaseUrl(stringValue(selected.get("endpoint"), fallback.baseUrl()), fallback.baseUrl()),
                stringValue(selected.get("apiKey"), fallback.apiKey()),
                resolveModelCode(selected, fallback.model()),
                normalizeTimeout(selected.get("requestTimeoutSeconds"), fallback.timeoutSeconds()),
                normalizeRetry(selected.get("maxRetryCount"), fallback.retryCount()),
                normalizeMaxTokens(selected.get("maxTokens"), fallback.maxTokens()),
                toDoubleValue(selected.get("temperature"), fallback.temperature()));
    }

    public RuntimeConfig resolveRequired() {
        QueryWrapper<SystemConfig> query = new QueryWrapper<>();
        query.eq("config_group", CONFIG_GROUP_AI_MODEL).orderByAsc("id");

        List<SystemConfig> configs = systemConfigMapper.selectList(query);
        if (configs == null || configs.isEmpty()) {
            throw new IllegalArgumentException(CONFIG_REQUIRED_MESSAGE);
        }

        Map<String, Object> selected = selectActivePayload(configs);
        if (selected.isEmpty()) {
            throw new IllegalArgumentException(CONFIG_REQUIRED_MESSAGE);
        }

        RuntimeConfig resolved = new RuntimeConfig(
                stringValue(selected.get("providerName"), "OpenAI Compatible"),
                stringValue(selected.get("websiteUrl"), ""),
                normalizeBaseUrl(stringValue(selected.get("endpoint"), ""), ""),
                stringValue(selected.get("apiKey"), ""),
                resolveModelCode(selected, ""),
                normalizeTimeout(selected.get("requestTimeoutSeconds"), 120),
                normalizeRetry(selected.get("maxRetryCount"), 2),
                normalizeMaxTokens(selected.get("maxTokens"), 2048),
                toDoubleValue(selected.get("temperature"), 0.4D));

        validateResolvedConfig(resolved);
        return resolved;
    }

    public String requiredConfigMessage() {
        return CONFIG_REQUIRED_MESSAGE;
    }

    private Map<String, Object> selectActivePayload(List<SystemConfig> configs) {
        Map<String, Object> firstEnabled = Collections.emptyMap();
        Map<String, Object> firstAny = Collections.emptyMap();

        for (SystemConfig config : configs) {
            Map<String, Object> payload = readJsonMap(config == null ? null : config.getConfigValue());
            if (payload.isEmpty()) {
                continue;
            }

            if (firstAny.isEmpty()) {
                firstAny = payload;
            }

            boolean enabled = toBooleanValue(payload.get("enabled"),
                    config != null && !"disabled".equalsIgnoreCase(safeText(config.getStatus())));
            boolean defaultModel = toBooleanValue(payload.get("defaultModel"), false);
            if (enabled && defaultModel) {
                return payload;
            }
            if (enabled && firstEnabled.isEmpty()) {
                firstEnabled = payload;
            }
        }

        return !firstEnabled.isEmpty() ? firstEnabled : firstAny;
    }

    private Map<String, Object> readJsonMap(String value) {
        if (value == null || value.trim().isEmpty()) {
            return Collections.emptyMap();
        }
        try {
            Map<String, Object> parsed = objectMapper.readValue(value, MAP_TYPE);
            return parsed == null ? Collections.emptyMap() : new LinkedHashMap<>(parsed);
        } catch (Exception ignored) {
            return Collections.emptyMap();
        }
    }

    private String resolveModelCode(Map<String, Object> payload, String fallback) {
        String modelCode = stringValue(payload.get("modelCode"), "");
        if (!modelCode.isBlank()) {
            return modelCode;
        }
        return stringValue(payload.get("modelName"), fallback);
    }

    private String normalizeBaseUrl(String raw, String fallback) {
        String value = raw == null || raw.isBlank() ? fallback : raw.trim();
        if (value.endsWith("/chat/completions")) {
            value = value.substring(0, value.length() - "/chat/completions".length());
        }
        while (value.endsWith("/")) {
            value = value.substring(0, value.length() - 1);
        }
        return value.isBlank() ? fallback : value;
    }

    private void validateResolvedConfig(RuntimeConfig runtimeConfig) {
        if (runtimeConfig == null) {
            throw new IllegalArgumentException(CONFIG_REQUIRED_MESSAGE);
        }
        if (runtimeConfig.baseUrl() == null || runtimeConfig.baseUrl().isBlank()) {
            throw new IllegalArgumentException(CONFIG_REQUIRED_MESSAGE + "：缺少 API 请求地址");
        }
        if (runtimeConfig.apiKey() == null || runtimeConfig.apiKey().isBlank()) {
            throw new IllegalArgumentException(CONFIG_REQUIRED_MESSAGE + "：缺少 API Key");
        }
        if (runtimeConfig.model() == null || runtimeConfig.model().isBlank()) {
            throw new IllegalArgumentException(CONFIG_REQUIRED_MESSAGE + "：缺少模型名称");
        }
    }

    private int normalizeTimeout(Object value, int fallback) {
        int normalized = toIntValue(value, fallback);
        return Math.max(30, Math.min(normalized, 240));
    }

    private int normalizeRetry(Object value, int fallback) {
        int normalized = toIntValue(value, fallback);
        return Math.max(0, Math.min(normalized, 3));
    }

    private int normalizeMaxTokens(Object value, int fallback) {
        int normalized = toIntValue(value, fallback);
        return Math.max(200, Math.min(normalized, 4000));
    }

    private double toDoubleValue(Object value, double fallback) {
        if (value instanceof Number number) {
            return number.doubleValue();
        }
        if (value instanceof String text) {
            try {
                return Double.parseDouble(text.trim());
            } catch (Exception ignored) {
                return fallback;
            }
        }
        return fallback;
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

    private String safeText(String value) {
        return value == null ? "" : value.trim();
    }

    public record RuntimeConfig(
            String providerName,
            String websiteUrl,
            String baseUrl,
            String apiKey,
            String model,
            int timeoutSeconds,
            int retryCount,
            int maxTokens,
            double temperature) {
    }
}
