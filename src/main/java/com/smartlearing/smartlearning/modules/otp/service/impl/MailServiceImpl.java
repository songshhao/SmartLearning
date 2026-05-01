package com.smartlearing.smartlearning.modules.otp.service.impl;

import com.smartlearing.smartlearning.modules.otp.service.MailService;

import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.MailException;
import org.springframework.stereotype.Service;
/**
 * 文件说明：Mail 服务实现，落地 验证码模块的核心业务逻辑。
 */

@Service
public class MailServiceImpl implements MailService {
  private final JavaMailSender sender;
  public MailServiceImpl(JavaMailSender sender) {
    this.sender = sender;
  }

  // 发送普通文本邮件，主要用于验证码通知。
  public void sendPlain(String from, String to, String subject, String text) {
    try {
      SimpleMailMessage msg = new SimpleMailMessage();
      msg.setFrom(from);
      msg.setTo(to);
      msg.setSubject(subject);
      msg.setText(text);
      sender.send(msg);
    } catch (MailException e) {
      throw new IllegalArgumentException(
          "邮件发送失败: " + (e.getMostSpecificCause() != null ? e.getMostSpecificCause().getMessage() : e.getMessage()));
    }
  }
}
