package com.smartlearing.smartlearning.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import javax.crypto.SecretKey;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
/**
 * 文件说明：JWT 鉴权过滤器，从请求头解析令牌并写入 Spring Security 上下文。
 */

public class JwtAuthenticationFilter extends OncePerRequestFilter {

  private final String secret;

  public JwtAuthenticationFilter(String secret) {
    this.secret = secret;
  }

  private static final Logger LOGGER = LoggerFactory.getLogger(JwtAuthenticationFilter.class);

  private SecretKey key() {
    return Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
  }

  @Override
  protected void doFilterInternal(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response,
      @NonNull FilterChain filterChain)
      throws ServletException, IOException {
    String header = request.getHeader("Authorization");
    if (header == null || header.isBlank()) {
      // 兼容某些工具可能使用的自定义头名（如 Knife4j 显示的 bearerAuth）
      header = request.getHeader("bearerAuth");
    }
    if (header != null) {
      String token = header.trim();
      while (token.regionMatches(true, 0, "Bearer ", 0, 7)) {
        token = token.substring(7).trim();
      }
      processToken(token, request);
    } else {
      // 尝试从查询参数获取（用于 WebSocket/SockJS 握手）
      String token = request.getParameter("token");
      if (token == null || token.isBlank()) {
        // 手动解析 QueryString 作为兜底
        String queryString = request.getQueryString();
        if (queryString != null && queryString.contains("token=")) {
          String[] pairs = queryString.split("&");
          for (String pair : pairs) {
            if (pair.startsWith("token=")) {
              token = pair.substring(6);
              break;
            }
          }
        }
      }
      if (token != null && !token.isBlank()) {
        LOGGER.debug("JWT token received from parameter or query string.");
        processToken(token, request);
      }
    }
    filterChain.doFilter(request, response);
  }

  private void processToken(String token, HttpServletRequest request) {
    if (token == null || token.isEmpty())
      return;
    try {
      Claims claims = Jwts.parser()
          .verifyWith(key())
          .build()
          .parseSignedClaims(token)
          .getPayload();
      String subject = claims.getSubject(); // userId as string
      @SuppressWarnings("unchecked")
      List<String> roles = (List<String>) claims.get("roles");
      List<GrantedAuthority> authorities = new ArrayList<>();
      if (roles != null) {
        for (String r : roles) {
          authorities.add(new SimpleGrantedAuthority("ROLE_" + r));
        }
      }
      Authentication auth = new UsernamePasswordAuthenticationToken(subject, null, authorities);
      SecurityContextHolder.getContext().setAuthentication(auth);
      LOGGER.debug("JWT parsed successfully.");
    } catch (Exception e) {
      SecurityContextHolder.clearContext();
      LOGGER.warn("JWT parse failed: {}", e.getMessage());
    }
  }
}
