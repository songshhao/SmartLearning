package com.smartlearing.smartlearning.modules.common.controller;

import com.smartlearing.smartlearning.modules.admin.service.SystemSettingsRuntimeService;
import com.smartlearing.smartlearning.param.Result;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
/**
 * 文件说明：公共模块控制器，负责该模块的接口入口与请求编排。
 */

@RestController
@RequestMapping("/api/upload")
public class UploadController {

  private static final Set<String> SUPPORTED_VIDEO_CONTENT_TYPES = Set.of(
      "video/mp4",
      "video/webm",
      "video/ogg",
      "video/quicktime",
      "video/x-matroska"
  );
  private static final Set<String> SUPPORTED_VIDEO_EXTENSIONS = Set.of(
      ".mp4",
      ".webm",
      ".ogg",
      ".mov",
      ".mkv"
  );

  private final SystemSettingsRuntimeService systemSettingsRuntimeService;

  public UploadController(SystemSettingsRuntimeService systemSettingsRuntimeService) {
    this.systemSettingsRuntimeService = systemSettingsRuntimeService;
  }

  private long resolveUploadLimitBytes() {
    long limitMb = Math.max(10L, systemSettingsRuntimeService.resolve().uploadLimitMb());
    return limitMb * 1024L * 1024L;
  }

  private void ensureFileWithinLimit(MultipartFile file) {
    if (file == null || file.isEmpty()) {
      throw new IllegalArgumentException("文件为空");
    }
    long limitMb = Math.max(10L, systemSettingsRuntimeService.resolve().uploadLimitMb());
    long limitBytes = limitMb * 1024L * 1024L;
    if (file.getSize() > limitBytes) {
      throw new IllegalArgumentException("上传文件不能超过 " + limitMb + "MB");
    }
  }

  @PreAuthorize("isAuthenticated()")
  @PostMapping(value = "/image", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  // 上传图片文件，并返回可直接访问的静态资源地址。
  public Result<Map<String, String>> uploadImage(@RequestPart("file") MultipartFile file,
      @RequestParam(value = "scene", defaultValue = "avatar") String scene) throws IOException {
    ensureFileWithinLimit(file);

    String contentType = file.getContentType();
    if (contentType == null || !contentType.matches("image/(png|jpe?g|webp)")) {
      throw new IllegalArgumentException("仅支持 PNG/JPG/WebP 图片");
    }

    String ext;
    switch (Objects.requireNonNull(contentType)) {
      case "image/png":
        ext = ".png";
        break;
      case "image/webp":
        ext = ".webp";
        break;
      default:
        ext = ".jpg";
    }

    Path baseDir = Paths.get("uploads", scene, LocalDate.now().toString());
    Files.createDirectories(baseDir);

    String filename = UUID.randomUUID() + ext;
    Path dest = baseDir.resolve(filename);
    try (InputStream in = file.getInputStream()) {
      Files.copy(in, dest, StandardCopyOption.REPLACE_EXISTING);
    }

    String url = "/uploads/" + scene + "/" + LocalDate.now() + "/" + filename;
    Map<String, String> data = new HashMap<>();
    data.put("url", url);
    data.put("filename", filename);
    return Result.success(data);
  }
  @PreAuthorize("isAuthenticated()")
  @PostMapping(value = "/video", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  // 上传视频文件，并返回可直接访问的静态资源地址。
  public Result<Map<String, String>> uploadVideo(@RequestPart("file") MultipartFile file,
      @RequestParam(value = "scene", defaultValue = "article") String scene) throws IOException {
    ensureFileWithinLimit(file);

    String contentType = normalizeContentType(file.getContentType());
    String ext = resolveVideoExtension(file);
    if (!isSupportedVideoFile(contentType, ext)) {
      throw new IllegalArgumentException("仅支持 MP4/WebM/OGG/MOV/MKV 视频");
    }

    Path baseDir = Paths.get("uploads", scene, LocalDate.now().toString());
    Files.createDirectories(baseDir);

    String filename = UUID.randomUUID() + ext;
    Path dest = baseDir.resolve(filename);
    try (InputStream in = file.getInputStream()) {
      Files.copy(in, dest, StandardCopyOption.REPLACE_EXISTING);
    }

    String url = "/uploads/" + scene + "/" + LocalDate.now() + "/" + filename;
    Map<String, String> data = new HashMap<>();
    data.put("url", url);
    data.put("filename", filename);
    return Result.success(data);
  }

  // 规整上传视频的 MIME 文本，避免大小写和空白干扰校验。
  private String normalizeContentType(String contentType) {
    if (contentType == null) {
      return "";
    }
    return contentType.trim().toLowerCase(Locale.ROOT);
  }

  // 从原始文件名中提取扩展名，作为 MIME 缺失时的兜底判断。
  private String resolveVideoExtension(MultipartFile file) {
    String originalName = file == null ? null : file.getOriginalFilename();
    if (originalName != null) {
      int lastDotIndex = originalName.lastIndexOf('.');
      if (lastDotIndex >= 0 && lastDotIndex < originalName.length() - 1) {
        return originalName.substring(lastDotIndex).toLowerCase(Locale.ROOT);
      }
    }

    String contentType = normalizeContentType(file == null ? null : file.getContentType());
    return switch (contentType) {
      case "video/webm" -> ".webm";
      case "video/ogg" -> ".ogg";
      case "video/quicktime" -> ".mov";
      case "video/x-matroska" -> ".mkv";
      default -> ".mp4";
    };
  }

  // 同时接受可信 MIME 和受支持扩展名，兼容部分浏览器返回空 MIME 的情况。
  private boolean isSupportedVideoFile(String contentType, String ext) {
    if (SUPPORTED_VIDEO_CONTENT_TYPES.contains(contentType)) {
      return true;
    }

    if ("application/octet-stream".equals(contentType) || contentType.isEmpty()) {
      return SUPPORTED_VIDEO_EXTENSIONS.contains(ext);
    }

    return contentType.startsWith("video/") && SUPPORTED_VIDEO_EXTENSIONS.contains(ext);
  }
}
