package com.smartlearing.smartlearning.interrupt;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.lang.Nullable;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.support.DefaultHandshakeHandler;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.util.Map;
/**
 * 文件说明：WebSocket 握手处理器，在连接建立阶段挂载用户主体信息。
 */

public class JwtHandshakeHandler extends DefaultHandshakeHandler {
  private final String secret;

  /**
   * ?? JWT ????????????????????
   */
  public JwtHandshakeHandler(String secret) {
    this.secret = secret;
  }

  /**
   * ???????? userId ????? token ???? WebSocket ????? Principal?
   */
  @Override
  protected Principal determineUser(ServerHttpRequest request, WebSocketHandler wsHandler,
      Map<String, Object> attributes) {
    String subject = (String) attributes.get("userId");
    if (subject == null) {
      String header = request.getHeaders().getFirst("Authorization");
      if (header == null || header.isBlank()) {
        header = request.getHeaders().getFirst("bearerAuth");
      }
      if (header == null) {
        String query = request.getURI().getQuery();
        if (query != null && query.contains("token=")) {
          for (String param : query.split("&")) {
            if (param.startsWith("token=")) {
              header = param.substring(6);
              break;
            }
          }
        }
      }
      if (header != null) {
        String token = header.trim();
        while (token.regionMatches(true, 0, "Bearer ", 0, 7)) {
          token = token.substring(7).trim();
        }
        try {
          SecretKey key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
          Claims claims = Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
          subject = claims.getSubject();
        } catch (Exception ignore) {
        }
      }
    }
    final String userId = subject == null ? "0" : subject;
    return new Principal() {
      // ???? WebSocket ??????????
      @Override
      public String getName() {
        return userId;
      }
    };
  }
}
