package com.smartlearing.smartlearning.modules.auth.param;

import io.swagger.v3.oas.annotations.media.Schema;
/**
 * 文件说明：CodeLogin 参数或视图对象，用于 认证模块接口的入参与出参承载。
 */

public class CodeLoginRequest {

  @Schema(description = "邮箱或手机号", example = "user@qq.com")
  private String account;

  @Schema(description = "6位验证码", example = "123456")
  private String code;

  // 移除注册专用字段，保持登录专用：仅 account + code

  public String getAccount() {
    return account;
  }

  public String getCode() {
    return code;
  }

}
