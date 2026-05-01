package com.smartlearing.smartlearning.security;

import org.springframework.stereotype.Component;
/**
 * 文件说明：密码强度校验器，按策略检查注册或修改密码时的复杂度。
 */

@Component
public class PasswordStrengthValidator {

    private final PasswordPolicyProperties props;

    public PasswordStrengthValidator(PasswordPolicyProperties props) {
        this.props = props;
    }

    // 按密码策略校验当前密码是否满足复杂度要求。
    public void validate(String password) {
        if (password == null || password.length() < props.getMinLength()) {
            throw new IllegalArgumentException("密码长度至少为" + props.getMinLength());
        }
        if (props.isRequireUppercase() && !password.matches(".*[A-Z].*")) {
            throw new IllegalArgumentException("密码需包含大写字母");
        }
        if (props.isRequireLowercase() && !password.matches(".*[a-z].*")) {
            throw new IllegalArgumentException("密码需包含小写字母");
        }
        if (props.isRequireDigit() && !password.matches(".*[0-9].*")) {
            throw new IllegalArgumentException("密码需包含数字");
        }
        if (props.isRequireSpecial() && !password.matches(".*[~!@#$%^&*()_+\\-={}\\[\\]|:;\\\"'<>.,?/`].*")) {
            throw new IllegalArgumentException("密码需包含特殊字符");
        }
    }
}
