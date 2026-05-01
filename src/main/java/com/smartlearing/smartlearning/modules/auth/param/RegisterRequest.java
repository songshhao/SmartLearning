package com.smartlearing.smartlearning.modules.auth.param;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
/**
 * 文件说明：注册 参数或视图对象，用于 认证模块接口的入参与出参承载。
 */

@Data
public class RegisterRequest {
    @Schema(description = "用户名", example = "user001")
    private String username;
    @Schema(description = "密码", example = "Aa123456!")
    private String password;
    @Schema(description = "昵称", example = "学习者")
    private String nickname;

    public String getUsername() {
        return username;
    }

    public String getPassword() {
        return password;
    }

    public String getNickname() {
        return nickname;
    }
}


