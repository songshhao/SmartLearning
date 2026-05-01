package com.smartlearing.smartlearning.modules.otp.service.impl;

import com.smartlearing.smartlearning.modules.otp.service.SmsService;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
/**
 * 文件说明：Sms 服务实现，落地 验证码模块的核心业务逻辑。
 */

@Service
public class SmsServiceImpl implements SmsService {
  private static final Logger log = LoggerFactory.getLogger(SmsService.class);

  // 模拟短信验证码发送，并把内容写入日志。
  public void sendCode(String phone, String code, int minutes) {
    // 真实项目接入短信网关；此处先打印模拟
    log.info("[SMS] send to {}, code={}, expire={}m", phone, code, minutes);
  }
}
