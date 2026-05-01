package com.smartlearing.smartlearning.security;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.List;
/**
 * 文件说明：JWT 工具类，负责令牌生成、解析与有效性校验。
 */

@Component
public class JwtTokenProvider {

  @Value("${jwt.secret}")
  private String secret;

  @Value("${jwt.issuer:SmartLearning}")
  private String issuer;

  @Value("${jwt.expire-minutes:120}")
  private long expireMinutes;

  // 根据配置密钥生成 JWT 签名密钥。
  private SecretKey getKey() {
    return Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
  }

  // 生成携带用户身份与角色信息的 JWT。
  public String createToken(Long userId, String username, List<String> roles) {
    Instant now = Instant.now();
    return Jwts.builder()
        .subject(String.valueOf(userId))
        .claim("username", username)
        .claim("roles", roles)
        .issuer(issuer)
        .issuedAt(Date.from(now))
        .expiration(Date.from(now.plus(expireMinutes, ChronoUnit.MINUTES)))
        .signWith(getKey())
        .compact();
  }
}
