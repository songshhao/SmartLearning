package com.smartlearing.smartlearning.modules.common.controller;

import com.smartlearing.smartlearning.modules.admin.service.SystemSettingsRuntimeService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class UploadControllerSystemSettingsTest {

  private SystemSettingsRuntimeService systemSettingsRuntimeService;
  private UploadController controller;

  @BeforeEach
  void setUp() {
    systemSettingsRuntimeService = mock(SystemSettingsRuntimeService.class);
    controller = new UploadController(systemSettingsRuntimeService);
  }

  @Test
  void uploadImageRejectsFileLargerThanConfiguredLimit() {
    when(systemSettingsRuntimeService.resolve()).thenReturn(new SystemSettingsRuntimeService.RuntimeSettings(
        "智学 AI 社区", "让学习、创作与协作在同一条工作流里完成闭环。", "open", 78, 10, true, true, true, false, java.util.List.of()
    ));

    byte[] content = new byte[11 * 1024 * 1024];
    MockMultipartFile file = new MockMultipartFile("file", "cover.png", "image/png", content);

    IllegalArgumentException error = assertThrows(IllegalArgumentException.class, () -> controller.uploadImage(file, "cover"));
    assertEquals("上传文件不能超过 10MB", error.getMessage());
  }
}
