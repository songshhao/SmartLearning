package com.smartlearing.smartlearning.modules.otp.service;
/**
 * 文件说明：Mail 服务接口，定义 验证码模块的业务能力。
 */

public interface MailService {
    void sendPlain(String from, String to, String subject, String text);
}