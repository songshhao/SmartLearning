package com.smartlearing.smartlearning.modules.otp.service.impl;

import com.smartlearing.smartlearning.modules.otp.service.OtpService;

import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;
/**
 * 文件说明：验证码 服务实现，落地 验证码模块的核心业务逻辑。
 */

@Service
public class OtpServiceImpl implements OtpService {
  private static class Code {
    String code;
    Instant expireAt;
  }

  private final Map<String, Code> store = new ConcurrentHashMap<>();
  private final Random random = new Random();

  // 生成验证码并写入带过期时间的内存缓存。
  public String generate(String key, int minutes) {
    String code = String.format("%06d", random.nextInt(1_000_000));
    Code c = new Code();
    c.code = code;
    c.expireAt = Instant.now().plusSeconds(minutes * 60L);
    store.put(key, c);
    return code;
  }

  // 校验验证码是否正确且未过期，成功后立即删除。
  public boolean verify(String key, String code) {
    Code c = store.get(key);
    if (c == null)
      return false;
    if (Instant.now().isAfter(c.expireAt)) {
      store.remove(key);
      return false;
    }
    boolean ok = c.code.equals(code);
    if (ok)
      store.remove(key);
    return ok;
  }
}
