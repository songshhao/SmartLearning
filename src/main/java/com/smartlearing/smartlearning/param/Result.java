package com.smartlearing.smartlearning.param;
/**
 * 文件说明：接口返回工具类，提供成功/失败响应的统一构造方法。
 */

public class Result<T> {
  private int code;
  private String message;
  private T data;
  private long timestamp;

  public Result() {
  }

  public static <T> Result<T> success(T data) {
    Result<T> r = new Result<>();
    r.code = 200;
    r.message = "OK";
    r.data = data;
    r.timestamp = System.currentTimeMillis();
    return r;
  }

  public static <T> Result<T> failure(int code, String message) {
    Result<T> r = new Result<>();
    r.code = code;
    r.message = message;
    r.data = null;
    r.timestamp = System.currentTimeMillis();
    return r;
  }

  public int getCode() {
    return code;
  }

  public String getMessage() {
    return message;
  }

  public T getData() {
    return data;
  }

  public long getTimestamp() {
    return timestamp;
  }

  public void setCode(int code) {
    this.code = code;
  }

  public void setMessage(String message) {
    this.message = message;
  }

  public void setData(T data) {
    this.data = data;
  }

  public void setTimestamp(long timestamp) {
    this.timestamp = timestamp;
  }
}
