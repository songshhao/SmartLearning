package com.smartlearing.smartlearning.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartlearing.smartlearning.modules.admin.service.SystemSettingsRuntimeService;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class MaintenanceModeFilterTest {

  private SystemSettingsRuntimeService systemSettingsRuntimeService;
  private MaintenanceModeFilter filter;
  private FilterChain filterChain;

  @BeforeEach
  void setUp() {
    systemSettingsRuntimeService = mock(SystemSettingsRuntimeService.class);
    filter = new MaintenanceModeFilter(systemSettingsRuntimeService, new ObjectMapper());
    filterChain = mock(FilterChain.class);
    SecurityContextHolder.clearContext();
  }

  @Test
  void maintenanceModeBlocksUserWriteRequests() throws Exception {
    when(systemSettingsRuntimeService.resolve()).thenReturn(new SystemSettingsRuntimeService.RuntimeSettings(
        "智学 AI 社区", "让学习、创作与协作在同一条工作流里完成闭环。", "open", 78, 512, true, true, true, true, java.util.List.of()
    ));
    SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken("9", null));

    MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/comment");
    MockHttpServletResponse response = new MockHttpServletResponse();

    filter.doFilter(request, response, filterChain);

    assertEquals(503, response.getStatus());
    verifyNoInteractions(filterChain);
  }

  @Test
  void maintenanceModeAllowsAdminWriteRequests() throws Exception {
    when(systemSettingsRuntimeService.resolve()).thenReturn(new SystemSettingsRuntimeService.RuntimeSettings(
        "智学 AI 社区", "让学习、创作与协作在同一条工作流里完成闭环。", "open", 78, 512, true, true, true, true, java.util.List.of()
    ));
    SecurityContextHolder.getContext().setAuthentication(
        new UsernamePasswordAuthenticationToken("1", null, java.util.List.of(() -> "ROLE_ADMIN"))
    );

    MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/admin/system/settings");
    MockHttpServletResponse response = new MockHttpServletResponse();

    filter.doFilter(request, response, filterChain);

    assertEquals(200, response.getStatus());
  }
}
