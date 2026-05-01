package com.smartlearing.smartlearning.security;

import com.smartlearing.smartlearning.modules.user.entity.User;
import com.smartlearing.smartlearning.modules.user.dao.UserMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.lang.NonNull;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Set;
/**
 * 文件说明：安全过滤器，限制被封禁用户执行发帖、评论、发消息等写操作。
 */

public class BannedUserWriteRestrictionFilter extends OncePerRequestFilter {

  private static final Set<String> SAFE_METHODS = Set.of("GET", "HEAD", "OPTIONS");
  private static final Set<String> WRITE_ALLOWED_PATH_PREFIXES = Set.of("/api/message");
  private static final String BANNED_MESSAGE = "抱歉，您的账号已被封禁，当前仅支持浏览";

  private final UserMapper userMapper;

  public BannedUserWriteRestrictionFilter(UserMapper userMapper) {
    this.userMapper = userMapper;
  }

  @Override
  protected void doFilterInternal(@NonNull HttpServletRequest request,
      @NonNull HttpServletResponse response,
      @NonNull FilterChain filterChain) throws ServletException, IOException {

    String method = request.getMethod();
    String path = request.getServletPath();

    if (SAFE_METHODS.contains(method) || isWriteAllowedPath(path)) {
      filterChain.doFilter(request, response);
      return;
    }

    Authentication auth = SecurityContextHolder.getContext().getAuthentication();
    Long userId = parseUserId(auth);
    if (userId == null) {
      filterChain.doFilter(request, response);
      return;
    }

    User user = userMapper.selectById(userId);
    if (user != null && user.getStatus() != null && user.getStatus() == 0) {
      response.setStatus(HttpServletResponse.SC_FORBIDDEN);
      response.setContentType("application/json;charset=UTF-8");
      response.getWriter().write("{\"code\":403,\"message\":\"" + BANNED_MESSAGE + "\"}");
      return;
    }

    filterChain.doFilter(request, response);
  }

  private boolean isWriteAllowedPath(String path) {
    if (path == null || path.isBlank()) {
      return false;
    }

    for (String prefix : WRITE_ALLOWED_PATH_PREFIXES) {
      if (path.equals(prefix) || path.startsWith(prefix + "/")) {
        return true;
      }
    }

    return false;
  }

  private Long parseUserId(Authentication auth) {
    if (auth == null || auth.getPrincipal() == null) {
      return null;
    }

    try {
      return Long.parseLong(String.valueOf(auth.getPrincipal()));
    } catch (Exception ignored) {
      return null;
    }
  }
}
