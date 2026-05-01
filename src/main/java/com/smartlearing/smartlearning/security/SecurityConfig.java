package com.smartlearing.smartlearning.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartlearing.smartlearning.modules.admin.service.SystemSettingsRuntimeService;
import com.smartlearing.smartlearning.modules.user.dao.UserMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

import java.io.IOException;

/**
 * 文件说明：Spring Security 主配置，定义放行规则、JWT 过滤链与 401 返回格式。
 */
@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    @Value("${jwt.secret}")
    private String jwtSecret;
    // 从请求头中解析 Bearer Token，并把登录用户写入 SecurityContext。
    @Bean
    // 注册 JWT 认证过滤器。
  public JwtAuthenticationFilter jwtAuthenticationFilter() {
        return new JwtAuthenticationFilter(jwtSecret);
    }
    // 在鉴权成功之后继续拦截写操作，阻止被封禁账号继续发帖、评论或发送消息。
    @Bean
    // 注册封禁用户写请求限制过滤器。
  public BannedUserWriteRestrictionFilter bannedUserWriteRestrictionFilter(UserMapper userMapper) {
        return new BannedUserWriteRestrictionFilter(userMapper);
    }
    @Bean
    // 注册系统维护模式限制过滤器。
  public MaintenanceModeFilter maintenanceModeFilter(SystemSettingsRuntimeService systemSettingsRuntimeService,
                                                     ObjectMapper objectMapper) {
        return new MaintenanceModeFilter(systemSettingsRuntimeService, objectMapper);
    }
    // 统一定义接口访问规则，并把 JWT 与封禁校验过滤器接入过滤链。
    @Bean
    // 组装 Spring Security 过滤链与接口权限规则。
  public SecurityFilterChain securityFilterChain(HttpSecurity http,
                                                 UserMapper userMapper,
                                                 SystemSettingsRuntimeService systemSettingsRuntimeService,
                                                 ObjectMapper objectMapper) throws Exception {
        http
                .csrf(csrf -> csrf.disable())
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(registry -> registry
                        .requestMatchers("/ws/**").permitAll() // WebSocket 握手端点允许匿名访问
                        .requestMatchers(
                                "/api/auth/**",
                                "/error",
                                "/favicon.ico",
                                "/doc.html",
                                "/doc.html/**",
                                "/webjars/**",
                                "/swagger-resources/**",
                                "/v3/api-docs/**",
                                "/swagger-ui.html",
                                "/swagger-ui/**",
                                "/uploads/**") // 登录、文档和上传资源允许匿名访问
                        .permitAll()
                        // 面向游客开放的只读接口，首页、详情页和用户主页都依赖这些数据
                        .requestMatchers(HttpMethod.GET,
                                "/api/system/public-settings",
                                "/api/article/**",
                                "/api/comment/**",
                                "/api/tag/**",
                                "/api/dict/**",
                                "/api/user/home/overview",
                                "/api/user/profile/basic",
                                "/api/user/*/profile",
                                "/api/user/*/showcase",
                                "/api/user/*/stats",
                                "/api/user/*/following",
                                "/api/user/*/followers")
                        .permitAll()
                        // 游客浏览文章详情时也会上报浏览量，因此这个接口同样允许匿名访问
                        .requestMatchers(HttpMethod.POST,
                                "/api/article/*/view")
                        .permitAll()
                        .anyRequest().authenticated())
                .httpBasic(httpBasic -> httpBasic.disable())
                .exceptionHandling(ex -> ex.authenticationEntryPoint(json401EntryPoint()));
        // 先执行 JWT 鉴权，把用户身份写入上下文。
        http.addFilterBefore(jwtAuthenticationFilter(), UsernamePasswordAuthenticationFilter.class);
        // 在写入权限检查前先判断系统是否处于维护模式。
        http.addFilterAfter(maintenanceModeFilter(systemSettingsRuntimeService, objectMapper), JwtAuthenticationFilter.class);
        // 再执行封禁写操作校验，避免被封禁账号继续执行写入类接口。
        http.addFilterAfter(bannedUserWriteRestrictionFilter(userMapper), MaintenanceModeFilter.class);
        return http.build();
    }
    // 未登录访问受保护资源时，统一返回 JSON，便于前端全局拦截处理。
    @Bean
    // 自定义未认证响应，统一返回 JSON 结构。
  public AuthenticationEntryPoint json401EntryPoint() {
        return (request, response, authException) -> {
            response.setStatus(HttpStatus.UNAUTHORIZED.value());
            response.setContentType("application/json;charset=UTF-8");
            String body = "{\"code\":401,\"message\":\"Unauthorized\"}";
            try {
                response.getWriter().write(body);
            } catch (IOException ignored) {
            }
        };
    }
    // 项目统一使用 BCrypt 保存密码摘要。
    @Bean
    // 注册密码加密器。
  public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
