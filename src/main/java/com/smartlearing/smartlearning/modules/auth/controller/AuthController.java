package com.smartlearing.smartlearning.modules.auth.controller;
import com.smartlearing.smartlearning.modules.auth.service.AuthService;
import com.smartlearing.smartlearning.modules.admin.service.SystemSettingsRuntimeService;

import com.smartlearing.smartlearning.modules.auth.param.LoginRequest;
// removed: traditional RegisterRequest
import com.smartlearing.smartlearning.modules.auth.param.CodeLoginRequest;
import com.smartlearing.smartlearning.modules.auth.param.RegisterByCodeRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.beans.factory.annotation.Value;

import java.util.HashMap;
import java.util.Map;
/**
 * 文件说明：认证模块控制器，负责该模块的接口入口与请求编排。
 */

@Tag(name = "鉴权")
@RestController
@RequestMapping("/api/auth")
public class AuthController {

  private final AuthService authService;
  private final SystemSettingsRuntimeService systemSettingsRuntimeService;
  private final com.smartlearing.smartlearning.modules.user.dao.UserMapper userMapper;
  @Value("${mail.from:${spring.mail.username}}")
  private String mailFrom;

  public AuthController(AuthService authService,
      SystemSettingsRuntimeService systemSettingsRuntimeService,
      com.smartlearing.smartlearning.modules.user.dao.UserMapper userMapper) {
    this.authService = authService;
    this.systemSettingsRuntimeService = systemSettingsRuntimeService;
    this.userMapper = userMapper;
  }

  private void ensureSelfServiceRegistrationOpen() {
    String mode = systemSettingsRuntimeService.resolve().registrationMode();
    if ("invite".equalsIgnoreCase(mode)) {
      throw new IllegalArgumentException("当前站点为邀请制注册，暂未开放自助注册");
    }
    if ("closed".equalsIgnoreCase(mode)) {
      throw new IllegalArgumentException("当前站点已关闭注册");
    }
  }

  @Operation(summary = "登录并获取 JWT", requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true, content = @Content(mediaType = "application/json", examples = {
      @ExampleObject(name = "智学账号+密码", value = "{\n  \"account\": \"1234567890\",\n  \"password\": \"Admin123!\"\n}"),
      @ExampleObject(name = "邮箱+密码", value = "{\n  \"account\": \"user@qq.com\",\n  \"password\": \"Aa123456!\"\n}"),
      @ExampleObject(name = "手机号+密码", value = "{\n  \"account\": \"13800000000\",\n  \"password\": \"Aa123456!\"\n}")
  })))
  @PostMapping("/login")
  // 根据账号和密码调用认证服务统一登录，并把 JWT 回传给前端保存。
  public ResponseEntity<Map<String, Object>> login(@RequestBody LoginRequest request) {
    String token = authService.loginByAccount(request.getAccount(), request.getPassword());
    Map<String, Object> resp = new HashMap<>();
    resp.put("token", token);
    return ResponseEntity.ok(resp);
  }

  @Operation(summary = "查看当前登录身份（调试用）")
  @org.springframework.security.access.prepost.PreAuthorize("isAuthenticated()")
  @GetMapping("/whoami")
  // 读取当前登录主体、角色以及基础头像昵称，方便前端初始化用户态。
  public ResponseEntity<Map<String, Object>> whoami() {
    org.springframework.security.core.Authentication auth = org.springframework.security.core.context.SecurityContextHolder
        .getContext().getAuthentication();
    String principal = auth != null && auth.getPrincipal() != null ? String.valueOf(auth.getPrincipal()) : null;
    java.util.List<String> roles = new java.util.ArrayList<>();
    if (auth != null && auth.getAuthorities() != null) {
      for (org.springframework.security.core.GrantedAuthority ga : auth.getAuthorities()) {
        roles.add(ga.getAuthority());
      }
    }
    Map<String, Object> resp = new HashMap<>();
    resp.put("userId", principal);
    resp.put("roles", roles);

    if (principal != null) {
      try {
        com.smartlearing.smartlearning.modules.user.entity.User u = userMapper.selectById(Long.parseLong(principal));
        if (u != null) {
          resp.put("nickname", u.getNickname() != null ? u.getNickname() : u.getUsername());
          resp.put("avatar", u.getAvatar());
        }
      } catch (Exception ignored) {
      }
    }

    return ResponseEntity.ok(resp);
  }

  // removed: traditional /register endpoint

  @Operation(summary = "发送邮箱验证码")
  @PostMapping("/send-code/email")
  // 向邮箱发送登录或注册用验证码，统一走服务层的验证码发送逻辑。
  public ResponseEntity<Map<String, Object>> sendEmailCode(
      @Parameter(example = "user@qq.com") @RequestParam String email) {
    authService.sendEmailCode(mailFrom, email, 5);
    Map<String, Object> resp = new HashMap<>();
    resp.put("ok", true);
    return ResponseEntity.ok(resp);
  }

  @Operation(summary = "发送短信验证码（模拟发送，控制台查看）")
  @PostMapping("/send-code/phone")
  // 向手机号发送模拟短信验证码，供验证码登录和注册流程使用。
  public ResponseEntity<Map<String, Object>> sendPhoneCode(
      @Parameter(example = "13800000000") @RequestParam String phone) {
    authService.sendPhoneCode(phone, 5);
    Map<String, Object> resp = new HashMap<>();
    resp.put("ok", true);
    return ResponseEntity.ok(resp);
  }

  @Operation(summary = "验证码登录（邮箱/手机，JSON Body）", requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true, content = @Content(mediaType = "application/json", examples = {
      @ExampleObject(name = "JSON 示例（手机）", value = "{\n  \"account\": \"13800000000\",\n  \"code\": \"123456\"\n}"),
      @ExampleObject(name = "JSON 示例（邮箱）", value = "{\n  \"account\": \"user@qq.com\",\n  \"code\": \"123456\"\n}")
  })))
  @PostMapping("/login-by-code")
  // 校验邮箱或手机号验证码，通过后直接签发 JWT 完成登录。
  public ResponseEntity<Map<String, Object>> loginByCode(@RequestBody CodeLoginRequest request) {
    String token = authService.loginByCode(request.getAccount(), request.getCode());
    Map<String, Object> resp = new HashMap<>();
    resp.put("token", token);
    return ResponseEntity.ok(resp);
  }

  @Operation(summary = "验证码注册预校验（仅校验验证码是否正确）", requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true, content = @Content(mediaType = "application/json", examples = {
      @ExampleObject(name = "JSON 示例（手机）", value = "{\n  \"account\": \"13800000000\",\n  \"code\": \"123456\"\n}"),
      @ExampleObject(name = "JSON 示例（邮箱）", value = "{\n  \"account\": \"user@qq.com\",\n  \"code\": \"123456\"\n}")
  })))
  @PostMapping("/register-by-code")
  // 仅做验证码预校验，并返回账号是否已存在，供注册页决定下一步提示。
  public ResponseEntity<Map<String, Object>> registerByCode(@RequestBody CodeLoginRequest request) {
    ensureSelfServiceRegistrationOpen();
    boolean ok = authService.verifyCode(request.getAccount(), request.getCode());
    Map<String, Object> resp = new HashMap<>();
    resp.put("ok", ok);
    resp.put("exists", authService.accountExists(request.getAccount()));
    return ResponseEntity.ok(resp);
  }

  @Operation(summary = "一步注册（验证码+昵称+密码）", description = "内部会先校验验证码，再创建用户并返回 userId（username 将自动生成10位智学账号）", requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true, content = @Content(mediaType = "application/json", examples = {
      @ExampleObject(name = "JSON 示例（手机）", value = "{\n  \"account\": \"13800000000\",\n  \"code\": \"123456\",\n  \"nickname\": \"学习者\",\n  \"password\": \"Aa123456!\"\n}"),
      @ExampleObject(name = "JSON 示例（邮箱）", value = "{\n  \"account\": \"user@qq.com\",\n  \"code\": \"123456\",\n  \"nickname\": \"学习者\",\n  \"password\": \"Aa123456!\"\n}")
  })))
  @PostMapping("/register-with-code")
  // 完成验证码注册并自动登录，前端拿到 token 后可直接进入系统。
  public ResponseEntity<Map<String, Object>> registerWithCode(@RequestBody RegisterByCodeRequest request) {
    ensureSelfServiceRegistrationOpen();
    String token = authService.registerByCode(
        request.getAccount(),
        request.getCode(),
        request.getNickname(),
        request.getPassword());
    Map<String, Object> resp = new HashMap<>();
    resp.put("token", token);
    return ResponseEntity.ok(resp);
  }
}
