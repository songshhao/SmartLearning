package com.smartlearing.smartlearning.modules.otp.service;
/**
 * 文件说明：Sms 服务接口，定义 验证码模块的业务能力。
 */

public interface SmsService {
    void sendCode(String phone, String code, int minutes);
}