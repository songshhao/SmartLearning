package com.smartlearing.smartlearning.modules.auth.param;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
/**
 * 文件说明：登录 参数或视图对象，用于 认证模块接口的入参与出参承载。
 */

@Data
public class LoginRequest {
  @Schema(description = "账号（可填用户名/邮箱/手机号）", example = "admin 或 13800000000 或 user@qq.com")
  private String account;
  @Schema(description = "密码", example = "admin123")
  private String password;

  public String getAccount() {
    return account;
  }

  public String getPassword() {
    return password;
  }
}
