package com.smartlearing.smartlearning.modules.auth.service.impl;

import com.smartlearing.smartlearning.modules.admin.service.SystemSettingsRuntimeService;
import com.smartlearing.smartlearning.modules.auth.service.AuthService;

import com.smartlearing.smartlearning.modules.user.entity.Role;
import com.smartlearing.smartlearning.modules.user.entity.User;
import com.smartlearing.smartlearning.modules.user.dao.RoleMapper;
import com.smartlearing.smartlearning.modules.user.dao.UserRoleMapper;
import com.smartlearing.smartlearning.modules.user.entity.UserRole;
import com.smartlearing.smartlearning.modules.user.dao.UserMapper;
import com.smartlearing.smartlearning.security.JwtTokenProvider;
import com.smartlearing.smartlearning.security.PasswordStrengthValidator;
import com.smartlearing.smartlearning.security.PasswordPolicyProperties;
import com.smartlearing.smartlearning.modules.otp.service.OtpService;
import com.smartlearing.smartlearning.modules.otp.service.MailService;
import com.smartlearing.smartlearning.modules.otp.service.SmsService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.stream.Collectors;
/**
 * 文件说明：认证 服务实现，落地 认证模块的核心业务逻辑。
 */

@Service
public class AuthServiceImpl implements AuthService {
  private final UserMapper userMapper;
  private final RoleMapper roleMapper;
  private final PasswordEncoder passwordEncoder;
  private final JwtTokenProvider jwtTokenProvider;
  private final PasswordStrengthValidator passwordStrengthValidator;
  private final UserRoleMapper userRoleMapper;
  private final PasswordPolicyProperties passwordPolicyProperties;
  private final OtpService otpService;
  private final MailService mailService;
  private final SmsService smsService;
  private final SystemSettingsRuntimeService systemSettingsRuntimeService;
  public AuthServiceImpl(UserMapper userMapper,
      RoleMapper roleMapper,
      PasswordEncoder passwordEncoder,
      JwtTokenProvider jwtTokenProvider,
      PasswordStrengthValidator passwordStrengthValidator,
      UserRoleMapper userRoleMapper,
      PasswordPolicyProperties passwordPolicyProperties,
      OtpService otpService,
      MailService mailService,
      SmsService smsService,
      SystemSettingsRuntimeService systemSettingsRuntimeService) {
    this.userMapper = userMapper;
    this.roleMapper = roleMapper;
    this.passwordEncoder = passwordEncoder;
    this.jwtTokenProvider = jwtTokenProvider;
    this.passwordStrengthValidator = passwordStrengthValidator;
    this.userRoleMapper = userRoleMapper;
    this.passwordPolicyProperties = passwordPolicyProperties;
    this.otpService = otpService;
    this.mailService = mailService;
    this.smsService = smsService;
    this.systemSettingsRuntimeService = systemSettingsRuntimeService;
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

  // 按智学账号执行密码登录，校验通过后生成携带角色信息的 JWT。
  public String login(String username, String rawPassword) {
    // 按配置对登录时密码执行强度校验（默认开启）
    if (passwordPolicyProperties.isEnforceOnLogin()) {
      passwordStrengthValidator.validate(rawPassword);
    }
    User user = userMapper.findByUsername(username);
    if (user == null) {
      throw new RuntimeException("用户不存在或已禁用");
    }
    if (!passwordEncoder.matches(rawPassword, user.getPassword())) {
      throw new RuntimeException("用户名或密码错误");
    }
    List<Role> roles = roleMapper.findByUserId(user.getId());
    List<String> roleCodes = roles.stream().map(Role::getCode).collect(Collectors.toList());
    return jwtTokenProvider.createToken(user.getId(), user.getUsername(), roleCodes);
  }

  // 自动识别邮箱、手机号或智学账号，并复用统一的密码登录流程。
  public String loginByAccount(String account, String rawPassword) {
    if (passwordPolicyProperties.isEnforceOnLogin()) {
      passwordStrengthValidator.validate(rawPassword);
    }
    User user = null;
    if (account.contains("@")) {
      user = userMapper.findByEmail(account);
    } else if (account.matches("^1[3-9]\\d{9}$")) {
      user = userMapper.findByPhone(account);
    } else {
      user = userMapper.findByUsername(account);
    }
    if (user == null) {
      throw new RuntimeException("用户不存在或已禁用");
    }
    if (!passwordEncoder.matches(rawPassword, user.getPassword())) {
      throw new RuntimeException("用户名或密码错误");
    }
    List<Role> roles = roleMapper.findByUserId(user.getId());
    List<String> roleCodes = roles.stream().map(Role::getCode).collect(Collectors.toList());
    return jwtTokenProvider.createToken(user.getId(), user.getUsername(), roleCodes);
  }

  // 为验证码注册的新用户生成数字型智学账号候选值，后续会再做去重。
  private String generateNumericUsername() {
    String base = String.valueOf(System.nanoTime());
    String ten = base.substring(Math.max(0, base.length() - 10));
    return ten;
  }

  // 执行传统注册流程：校验用户名与密码，创建用户并绑定默认角色。
  public Long register(String username, String rawPassword, String nickname) {
    ensureSelfServiceRegistrationOpen();
    // 强度校验
    passwordStrengthValidator.validate(rawPassword);
    // 重名检查
    if (username == null || username.isEmpty()) {
      username = generateNumericUsername();
      while (userMapper.findByUsername(username) != null) {
        username = generateNumericUsername();
      }
    } else {
      if (userMapper.findByUsername(username) != null) {
        throw new RuntimeException("用户名已存在");
      }
    }
    User u = new User();
    u.setUsername(username);
    u.setPassword(passwordEncoder.encode(rawPassword));
    u.setNickname(nickname != null ? nickname : username);
    u.setStatus(1);
    userMapper.insert(u);
    // 赋予默认 USER 角色
    // 这里直接查询角色并插入关联
    Role userRole = roleMapper.findByCode("USER");
    if (userRole != null) {
      UserRole ur = new UserRole();
      ur.setUserId(u.getId());
      ur.setRoleId(userRole.getId());
      userRoleMapper.insert(ur);
    }
    return u.getId();
  }

  // 生成邮箱验证码并通过邮件服务发送，同时写入带过期时间的验证码缓存。
  public void sendEmailCode(String fromAddress, String email, int expireMinutes) {
    String key = "email:" + email;
    String code = otpService.generate(key, expireMinutes);
    String subject = "SmartLearning 登录/注册验证码";
    String text = "您的验证码为：" + code + "，" + expireMinutes + "分钟内有效。请勿泄露。";
    mailService.sendPlain(fromAddress, email, subject, text);
  }

  // 通过邮箱验证码完成无密码登录；若账号不存在则自动补建用户并签发令牌。
  public String loginOrRegisterByEmailCode(String email, String code) {
    String key = "email:" + email;
    if (!otpService.verify(key, code)) {
      throw new IllegalArgumentException("验证码错误或已过期");
    }
    User user = userMapper.findByEmail(email);
    if (user == null) {
      ensureSelfServiceRegistrationOpen();
      String baseName = email.split("@")[0];
      String username = baseName;
      int suffix = 1;
      while (userMapper.findByUsername(username) != null) {
        username = baseName + suffix++;
      }
      String randomStrong = "Aa1!" + System.currentTimeMillis();
      passwordStrengthValidator.validate(randomStrong);
      user = new User();
      user.setUsername(username);
      user.setPassword(passwordEncoder.encode(randomStrong));
      user.setEmail(email);
      user.setNickname(baseName);
      user.setStatus(1);
      userMapper.insert(user);
      Role userRole = roleMapper.findByCode("USER");
      if (userRole != null) {
        UserRole ur = new UserRole();
        ur.setUserId(user.getId());
        ur.setRoleId(userRole.getId());
        userRoleMapper.insert(ur);
      }
    }
    List<Role> roles = roleMapper.findByUserId(user.getId());
    List<String> roleCodes = roles.stream().map(Role::getCode).collect(Collectors.toList());
    return jwtTokenProvider.createToken(user.getId(), user.getUsername(), roleCodes);
  }

  // 生成手机验证码并委托短信服务发送，当前实现以模拟发送为主。
  public void sendPhoneCode(String phone, int expireMinutes) {
    String key = "phone:" + phone;
    String code = otpService.generate(key, expireMinutes);
    // 通过 SmsService 发送（模拟）
    smsService.sendCode(phone, code, expireMinutes);
  }

  /**
   * 仅校验验证码是否正确（供注册流程调用）。
   */
  public boolean verifyCode(String account, String code) {
    boolean isPhone = account != null && account.matches("^1[3-9]\\d{9}$");
    boolean isEmail = account != null && account.contains("@");
    if (!isPhone && !isEmail) {
      throw new IllegalArgumentException("账号格式错误，请使用邮箱或手机号");
    }

    String key = (isPhone ? "phone:" : "email:") + account;
    return otpService.verify(key, code);
  }

  /**
   * 验证码登录（邮箱或手机号）。仅当用户已存在且验证码正确时颁发 JWT。
   */
  public String loginByCode(String account, String code) {
    if (!verifyCode(account, code)) {
      throw new IllegalArgumentException("验证码错误或已过期");
    }

    boolean isPhone = account != null && account.matches("^1[3-9]\\d{9}$");
    User user = isPhone ? userMapper.findByPhone(account) : userMapper.findByEmail(account);
    if (user == null) {
      throw new RuntimeException("用户不存在，请先完成注册");
    }
    List<Role> roles = roleMapper.findByUserId(user.getId());
    List<String> roleCodes = roles.stream().map(Role::getCode).collect(Collectors.toList());
    return jwtTokenProvider.createToken(user.getId(), user.getUsername(), roleCodes);
  }

  /**
   * 一步注册：先校验验证码，再创建用户（自动生成10位智学账号）。
   */
  public String registerByCode(String account, String code, String nickname, String password) {
    ensureSelfServiceRegistrationOpen();
    if (!verifyCode(account, code)) {
      throw new IllegalArgumentException("验证码错误或已过期");
    }
    if (nickname == null || nickname.isBlank()) {
      throw new IllegalArgumentException("昵称不能为空");
    }
    passwordStrengthValidator.validate(password);

    boolean isPhone = account != null && account.matches("^1[3-9]\\d{9}$");
    boolean isEmail = account != null && account.contains("@");
    if (!isPhone && !isEmail) {
      throw new IllegalArgumentException("账号格式错误，请使用邮箱或手机号");
    }

    // 防止重复注册
    User existed = isPhone ? userMapper.findByPhone(account) : userMapper.findByEmail(account);
    if (existed != null) {
      throw new IllegalArgumentException("该账号已注册，请直接登录");
    }

    String username = generateNumericUsername();
    while (userMapper.findByUsername(username) != null) {
      username = generateNumericUsername();
    }

    User user = new User();
    user.setUsername(username);
    user.setPassword(passwordEncoder.encode(password));
    if (isPhone) {
      user.setPhone(account);
    } else {
      user.setEmail(account);
    }
    user.setNickname(nickname);
    user.setStatus(1);
    userMapper.insert(user);

    Role userRole = roleMapper.findByCode("USER");
    if (userRole != null) {
      UserRole ur = new UserRole();
      ur.setUserId(user.getId());
      ur.setRoleId(userRole.getId());
      userRoleMapper.insert(ur);
    }
    // 自动登录：返回 JWT
    List<Role> roles = roleMapper.findByUserId(user.getId());
    List<String> roleCodes = roles.stream().map(Role::getCode).collect(Collectors.toList());
    return jwtTokenProvider.createToken(user.getId(), user.getUsername(), roleCodes);
  }

  /**
   * 查询账号是否已存在（支持邮箱/手机号/智学账号）。
   */
  public boolean accountExists(String account) {
    if (account == null || account.isBlank())
      return false;
    if (account.contains("@")) {
      return userMapper.findByEmail(account) != null;
    }
    if (account.matches("^1[3-9]\\d{9}$")) {
      return userMapper.findByPhone(account) != null;
    }
    return userMapper.findByUsername(account) != null;
  }

  /**
   * 旧的合并逻辑（已不推荐）。保留以向后兼容现有调用。
   */
  public String loginOrRegisterByCode(String account, String code, String nicknameIfNew, String passwordIfNew) {
    // 先尝试登录
    try {
      return loginByCode(account, code);
    } catch (RuntimeException ignore) {
      // 用户不存在则继续走注册逻辑（保持兼容）
    }

    boolean isPhone = account != null && account.matches("^1[3-9]\\d{9}$");
    User user = isPhone ? userMapper.findByPhone(account) : userMapper.findByEmail(account);
    if (user == null) {
      ensureSelfServiceRegistrationOpen();
      // 新用户：强制要求昵称与密码
      if (passwordIfNew == null || passwordIfNew.isBlank()) {
        throw new IllegalArgumentException("passwordIfNew 为必填项");
      }
      if (nicknameIfNew == null || nicknameIfNew.isBlank()) {
        throw new IllegalArgumentException("nicknameIfNew 为必填项");
      }
      String username = generateNumericUsername();
      while (userMapper.findByUsername(username) != null) {
        username = generateNumericUsername();
      }
      passwordStrengthValidator.validate(passwordIfNew);

      user = new User();
      user.setUsername(username);
      user.setPassword(passwordEncoder.encode(passwordIfNew));
      if (isPhone) {
        user.setPhone(account);
      } else {
        user.setEmail(account);
      }
      user.setNickname(nicknameIfNew);
      user.setStatus(1);
      userMapper.insert(user);

      Role userRole = roleMapper.findByCode("USER");
      if (userRole != null) {
        UserRole ur = new UserRole();
        ur.setUserId(user.getId());
        ur.setRoleId(userRole.getId());
        userRoleMapper.insert(ur);
      }
    }

    List<Role> roles = roleMapper.findByUserId(user.getId());
    List<String> roleCodes = roles.stream().map(Role::getCode).collect(Collectors.toList());
    return jwtTokenProvider.createToken(user.getId(), user.getUsername(), roleCodes);
  }
}
