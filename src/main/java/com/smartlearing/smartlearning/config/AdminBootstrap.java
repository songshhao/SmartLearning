package com.smartlearing.smartlearning.config;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.smartlearing.smartlearning.modules.user.entity.Role;
import com.smartlearing.smartlearning.modules.user.entity.User;
import com.smartlearing.smartlearning.modules.user.entity.UserRole;
import com.smartlearing.smartlearning.modules.user.dao.RoleMapper;
import com.smartlearing.smartlearning.modules.user.dao.UserMapper;
import com.smartlearing.smartlearning.modules.user.dao.UserRoleMapper;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
/**
 * 文件说明：启动时初始化默认角色与 `admin` 管理员账号。
 */

@Component
@Order(1)
@ConditionalOnProperty(prefix = "smartlearning.bootstrap.admin", name = "enabled", havingValue = "true", matchIfMissing = true)
public class AdminBootstrap implements CommandLineRunner {

  private final UserMapper userMapper;
  private final RoleMapper roleMapper;
  private final UserRoleMapper userRoleMapper;
  private final PasswordEncoder passwordEncoder;

  public AdminBootstrap(UserMapper userMapper,
      RoleMapper roleMapper,
      UserRoleMapper userRoleMapper,
      PasswordEncoder passwordEncoder) {
    this.userMapper = userMapper;
    this.roleMapper = roleMapper;
    this.userRoleMapper = userRoleMapper;
    this.passwordEncoder = passwordEncoder;
  }

  @Override
  public void run(String... args) {
    // 确保基础角色存在
    Role userRole = roleMapper.findByCode("USER");
    if (userRole == null) {
      userRole = new Role();
      userRole.setCode("USER");
      userRole.setName("普通用户");
      roleMapper.insert(userRole);
    }
    Role adminRole = roleMapper.findByCode("ADMIN");
    if (adminRole == null) {
      adminRole = new Role();
      adminRole.setCode("ADMIN");
      adminRole.setName("管理员");
      roleMapper.insert(adminRole);
    }

    // 确保管理员存在
    User admin = userMapper.findByUsername("admin");
    if (admin == null) {
      admin = new User();
      admin.setUsername("admin");
      admin.setNickname("管理员");
      admin.setStatus(1);
      admin.setPassword(passwordEncoder.encode("Admin123!"));
      userMapper.insert(admin);
    } else {
      // 强制设置为强密码，便于首次登录（开发环境）
      admin.setPassword(passwordEncoder.encode("Admin123!"));
      userMapper.updateById(admin);
    }

    // 绑定管理员角色
    Long adminId = admin.getId();
    Long roleId = adminRole.getId();
    Long count = userRoleMapper.selectCount(new QueryWrapper<UserRole>()
        .eq("user_id", adminId)
        .eq("role_id", roleId));
    if (count == null || count == 0) {
      UserRole ur = new UserRole();
      ur.setUserId(adminId);
      ur.setRoleId(roleId);
      userRoleMapper.insert(ur);
    }
  }
}
