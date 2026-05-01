package com.smartlearing.smartlearning.modules.admin.controller;

import com.smartlearing.smartlearning.modules.admin.service.SystemSettingsRuntimeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

@Tag(name = "系统公共设置")
@RestController
@RequestMapping("/api/system")
public class SystemPublicController {

    private final SystemSettingsRuntimeService systemSettingsRuntimeService;

    public SystemPublicController(SystemSettingsRuntimeService systemSettingsRuntimeService) {
        this.systemSettingsRuntimeService = systemSettingsRuntimeService;
    }

    @Operation(summary = "获取公开站点设置")
    @GetMapping("/public-settings")
    public Map<String, Object> publicSettings() {
        SystemSettingsRuntimeService.RuntimeSettings settings = systemSettingsRuntimeService.resolve();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("siteName", settings.siteName());
        result.put("siteSlogan", settings.siteSlogan());
        return result;
    }
}
