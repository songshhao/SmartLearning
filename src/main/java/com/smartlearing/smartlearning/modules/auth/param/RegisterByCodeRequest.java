package com.smartlearing.smartlearning.modules.auth.param;

import io.swagger.v3.oas.annotations.media.Schema;
/**
 * 文件说明：RegisterByCode 参数或视图对象，用于 认证模块接口的入参与出参承载。
 */

public class RegisterByCodeRequest {

  @Schema(description = "邮箱或手机号", example = "user@qq.com")
  private String account;

  @Schema(description = "6位验证码", example = "123456")
  private String code;

  @Schema(description = "昵称", example = "学习者")
  private String nickname;

  @Schema(description = "登录密码（需符合强度策略）", example = "Aa123456!")
  private String password;

  public String getAccount() {
    return account;
  }

  public String getCode() {
    return code;
  }

  public String getNickname() {
    return nickname;
  }

  public String getPassword() {
    return password;
  }
}
