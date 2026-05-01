package com.smartlearing.smartlearning.interrupt;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.lang.Nullable;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;

import javax.crypto.SecretKey;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;
/**
 * 文件说明：WebSocket 握手拦截器，从请求里提取并校验 JWT。
 */

public class JwtHandshakeInterceptor implements HandshakeInterceptor {

    private static final Logger log = LoggerFactory.getLogger(JwtHandshakeInterceptor.class);

    private final String secret;

    /**
     * ?? JWT ?????????????????
     */
    public JwtHandshakeInterceptor(String secret) {
        this.secret = secret;
    }

    /**
     * ? WebSocket ??????????????????? ID ???????
     */
    @Override
    public boolean beforeHandshake(ServerHttpRequest request, ServerHttpResponse response, WebSocketHandler wsHandler,
            Map<String, Object> attributes) {
        String path = request.getURI() != null ? request.getURI().getPath() : "<unknown>";
        log.debug("[WS-Handshake] Start path={}", path);

        String tokenSource = "Header:Authorization";
        String token = request.getHeaders().getFirst("Authorization");
        if (token == null || token.isBlank()) {
            token = request.getHeaders().getFirst("bearerAuth");
            tokenSource = "Header:bearerAuth";
        }

        if (token == null || token.isBlank()) {
            token = extractTokenFromQuery(request.getURI() != null ? request.getURI().getRawQuery() : null);
            tokenSource = "QueryParam";
        }

        if (token == null || token.isBlank()) {
            log.debug("[WS-Handshake] Reject: token missing");
            return false;
        }

        token = token.trim();
        while (token.regionMatches(true, 0, "Bearer ", 0, 7)) {
            token = token.substring(7).trim();
        }

        if (token.isEmpty()) {
            log.debug("[WS-Handshake] Reject: token empty after normalization");
            return false;
        }

        try {
            SecretKey key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
            Claims claims = Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
            String subject = claims.getSubject();
            if (subject == null || subject.isBlank()) {
                log.debug("[WS-Handshake] Reject: subject missing");
                return false;
            }

            attributes.put("userId", subject);
            log.debug("[WS-Handshake] Success via {}", tokenSource);
            return true;
        } catch (Exception e) {
            log.debug("[WS-Handshake] Reject: JWT validation failed ({})", e.getMessage());
            return false;
        }
    }

    /**
     * ????????????? token??? URL ?????
     */
    private String extractTokenFromQuery(@Nullable String query) {
        if (query == null || query.isBlank()) {
            return null;
        }

        for (String pair : query.split("&")) {
            if (pair == null || pair.isBlank()) {
                continue;
            }

            int idx = pair.indexOf('=');
            if (idx <= 0) {
                continue;
            }

            String key = URLDecoder.decode(pair.substring(0, idx), StandardCharsets.UTF_8);
            if (!"token".equals(key)) {
                continue;
            }

            String value = pair.substring(idx + 1);
            return URLDecoder.decode(value, StandardCharsets.UTF_8);
        }

        return null;
    }

    /**
     * ???????????????????????
     */
    @Override
    public void afterHandshake(ServerHttpRequest request, ServerHttpResponse response, WebSocketHandler wsHandler,
            @Nullable Exception exception) {
    }
}
