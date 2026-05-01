package com.smartlearing.smartlearning.interrupt;

import com.smartlearing.smartlearning.param.Result;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mail.MailException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
/**
 * 文件说明：全局异常处理器，把运行时异常转换成统一的接口响应。
 */

@RestControllerAdvice
public class GlobalExceptionHandler {

  @ExceptionHandler(IllegalArgumentException.class)
  public ResponseEntity<Result<Void>> handleIllegalArgument(IllegalArgumentException e) {
    return ResponseEntity.status(HttpStatus.BAD_REQUEST)
        .body(Result.failure(400, e.getMessage()));
  }

  @ExceptionHandler({MaxUploadSizeExceededException.class, MultipartException.class})
  public ResponseEntity<Result<Void>> handleMultipartUpload(Exception e) {
    return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE)
        .body(Result.failure(413, "Upload file is too large. Max allowed size is 200MB."));
  }

  @ExceptionHandler(RuntimeException.class)
  public ResponseEntity<Result<Void>> handleRuntime(RuntimeException e) {
    String msg = e.getMessage();

    if (msg != null && (msg.contains("用户名或密码错误") || msg.contains("用户不存在或已禁用"))) {
      return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
          .body(Result.failure(401, "用户名或密码错误"));
    }

    if (msg != null && msg.contains("抱歉，您的账号已被封禁")) {
      return ResponseEntity.status(HttpStatus.FORBIDDEN)
          .body(Result.failure(403, msg));
    }

    if (isLearningPlanRuntime(e) || (msg != null && msg.contains("SiliconFlow"))) {
      String detail = (msg == null || msg.isBlank()) ? "学习计划服务暂时不可用，请稍后重试" : msg;
      e.printStackTrace();
      return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
          .body(Result.failure(502, detail));
    }

    e.printStackTrace();
    return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
        .body(Result.failure(500, "服务器开小差了，请稍后重试"));
  }

  @ExceptionHandler(AuthenticationException.class)
  public ResponseEntity<Result<Void>> handleAuth(AuthenticationException e) {
    return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
        .body(Result.failure(401, "Unauthorized"));
  }

  @ExceptionHandler(AccessDeniedException.class)
  public ResponseEntity<Result<Void>> handleAccessDenied(AccessDeniedException e) {
    return ResponseEntity.status(HttpStatus.FORBIDDEN)
        .body(Result.failure(403, "Forbidden"));
  }

  @ExceptionHandler(MailException.class)
  public ResponseEntity<Result<Void>> handleMail(MailException e) {
    String msg = "邮件发送失败："
        + (e.getMostSpecificCause() != null ? e.getMostSpecificCause().getMessage() : e.getMessage());
    return ResponseEntity.status(HttpStatus.BAD_REQUEST)
        .body(Result.failure(400, msg));
  }

  @ExceptionHandler(DataIntegrityViolationException.class)
  public ResponseEntity<Result<Void>> handleDataIntegrity(DataIntegrityViolationException e) {
    return ResponseEntity.status(HttpStatus.BAD_REQUEST)
        .body(Result.failure(400, "参数不合法或缺失，违反数据库约束"));
  }

  private boolean isLearningPlanRuntime(RuntimeException e) {
    if (e == null) {
      return false;
    }

    for (StackTraceElement element : e.getStackTrace()) {
      String className = element.getClassName();
      if (className != null && className.contains("LearningPlanService")) {
        return true;
      }
    }
    return false;
  }
}
