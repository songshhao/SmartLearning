package com.smartlearing.smartlearning.modules.otp.service;
/**
 * 文件说明：验证码 服务接口，定义 验证码模块的业务能力。
 */

public interface OtpService {
    String generate(String key, int minutes);

    boolean verify(String key, String code);
}