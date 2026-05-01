package com.smartlearing.smartlearning.security;

import com.smartlearing.smartlearning.modules.admin.service.SystemSettingsRuntimeService;
import com.smartlearing.smartlearning.param.Result;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.lang.NonNull;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Set;

public class MaintenanceModeFilter extends OncePerRequestFilter {

  private static final Set<String> SAFE_METHODS = Set.of("GET", "HEAD", "OPTIONS");
  private static final Set<String> BYPASS_PATH_PREFIXES = Set.of("/uploads", "/ws");
  private static final Set<String> BYPASS_PATHS = Set.of(
      "/api/auth/login",
      "/api/auth/login-by-code",
      "/api/auth/send-code/email",
      "/api/auth/send-code/phone"
  );

  private final SystemSettingsRuntimeService systemSettingsRuntimeService;
  private final ObjectMapper objectMapper;

  public MaintenanceModeFilter(SystemSettingsRuntimeService systemSettingsRuntimeService, ObjectMapper objectMapper) {
    this.systemSettingsRuntimeService = systemSettingsRuntimeService;
    this.objectMapper = objectMapper;
  }

  @Override
  protected void doFilterInternal(@NonNull HttpServletRequest request,
      @NonNull HttpServletResponse response,
      @NonNull FilterChain filterChain) throws ServletException, IOException {

    if (!systemSettingsRuntimeService.resolve().maintenanceMode()) {
      filterChain.doFilter(request, response);
      return;
    }

    String method = request.getMethod();
    String path = request.getServletPath();
    if (SAFE_METHODS.contains(method) || isBypassPath(path) || isAdminRequest()) {
      filterChain.doFilter(request, response);
      return;
    }

    response.setStatus(HttpServletResponse.SC_SERVICE_UNAVAILABLE);
    response.setContentType("application/json;charset=UTF-8");
    response.getWriter().write(objectMapper.writeValueAsString(
        Result.failure(503, "系统维护中，暂时关闭写入与注册操作，请稍后再试")
    ));
  }

  private boolean isBypassPath(String path) {
    if (path == null || path.isBlank()) {
      return false;
    }
    if (BYPASS_PATHS.contains(path)) {
      return true;
    }
    for (String prefix : BYPASS_PATH_PREFIXES) {
      if (path.equals(prefix) || path.startsWith(prefix)) {
        return true;
      }
    }
    return false;
  }

  private boolean isAdminRequest() {
    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
    if (authentication == null || authentication.getAuthorities() == null) {
      return false;
    }

    for (GrantedAuthority authority : authentication.getAuthorities()) {
      if (authority != null && "ROLE_ADMIN".equals(authority.getAuthority())) {
        return true;
      }
    }
    return false;
  }
}
