package com.smartlearing.smartlearning.interrupt;

import com.smartlearing.smartlearning.param.Result;
import org.springframework.core.MethodParameter;
import org.springframework.http.MediaType;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;
/**
 * 文件说明：响应增强器，把普通控制器返回值统一包装为项目约定结构。
 */

@RestControllerAdvice
public class ResponseWrapperAdvice implements ResponseBodyAdvice<Object> {

  private static final String[] EXCLUDE_PATH_PREFIX = new String[] {
      "/swagger", "/v3/api-docs", "/swagger-ui", "/webjars", "/error"
  };

  @Override
  public boolean supports(MethodParameter returnType, Class converterType) {
    return true;
  }

  @Override
  public Object beforeBodyWrite(Object body, MethodParameter returnType, MediaType selectedContentType,
      Class selectedConverterType, ServerHttpRequest request, ServerHttpResponse response) {
    String path = request.getURI() != null ? request.getURI().getPath() : "";
    for (String p : EXCLUDE_PATH_PREFIX) {
      if (path.startsWith(p)) {
        return body;
      }
    }
    if (body == null) {
      return Result.success(null);
    }
    if (body instanceof Result) {
      return body;
    }
    // 直接返回字符串等简单类型时，交给原始转换器，避免双封装问题
    if (body instanceof String || body.getClass().isPrimitive()) {
      return body;
    }
    return Result.success(body);
  }
}
