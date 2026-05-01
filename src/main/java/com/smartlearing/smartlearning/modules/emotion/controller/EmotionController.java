package com.smartlearing.smartlearning.modules.emotion.controller;

import com.smartlearing.smartlearning.modules.emotion.param.EmotionAnalyzeRequest;
import com.smartlearing.smartlearning.modules.emotion.service.EmotionService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/emotion")
public class EmotionController {

  private final EmotionService emotionService;

  public EmotionController(EmotionService emotionService) {
    this.emotionService = emotionService;
  }

  @PreAuthorize("isAuthenticated()")
  @PostMapping("/analyze")
  public Map<String, Object> analyze(@RequestBody EmotionAnalyzeRequest request,
      Authentication authentication) {
    return emotionService.analyzeAndStore(resolveUserId(authentication), request);
  }

  @PreAuthorize("isAuthenticated()")
  @GetMapping("/my-records")
  public List<Map<String, Object>> myRecords(Authentication authentication) {
    return emotionService.listMyRecords(resolveUserId(authentication));
  }

  private Long resolveUserId(Authentication authentication) {
    if (authentication == null || authentication.getName() == null) {
      throw new IllegalArgumentException("未登录用户无法查看情绪记录");
    }
    return Long.parseLong(authentication.getName());
  }
}
